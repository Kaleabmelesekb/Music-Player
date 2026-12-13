package dev.sonara.player

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sonara.player.data.Album
import dev.sonara.player.data.Artist
import dev.sonara.player.data.AlbumSort
import dev.sonara.player.data.ArtistSort
import dev.sonara.player.data.Folder
import dev.sonara.player.data.Genre
import dev.sonara.player.data.MediaRepository
import dev.sonara.player.data.Playlist
import dev.sonara.player.data.Settings
import dev.sonara.player.data.Vault
import dev.sonara.player.data.Song
import dev.sonara.player.data.SongSort
import dev.sonara.player.data.Video
import dev.sonara.player.data.VideoFolder
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.ui.BoolPref
import dev.sonara.player.ui.IntPref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the user is, above the four main tabs. */
sealed interface Route {
    data class AlbumPage(val albumId: Long, val title: String) : Route
    data class ArtistPage(val name: String) : Route
    data class PlaylistPage(val id: Long) : Route
    data class FolderPage(val path: String) : Route
    data class Smart(val kind: SmartKind) : Route
    data class GenrePage(val name: String) : Route
    data class VideoFolderPage(val path: String) : Route
    data object Vault : Route
    data object Equalizer : Route
    data object Network : Route
    data object Search : Route
    data object Settings : Route
}

enum class SmartKind(val title: String) { Favorites("Favorites"), RecentlyAdded("Recently added"), MostPlayed("Most played"), RecentlyPlayed("Recently played") }

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    private val store get() = PlayerHub.store

    init {
        PlayerHub.init(app)
    }

    // -- library ---------------------------------------------------------------------------------------------

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs
    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums
    private val _artists = MutableStateFlow<List<Artist>>(emptyList())
    val artists: StateFlow<List<Artist>> = _artists
    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var hasPermission by mutableStateOf(false)

    private var byId: Map<Long, Song> = emptyMap()
    fun song(id: Long): Song? = byId[id]

    private val _genres = MutableStateFlow<List<Genre>>(emptyList())
    val genres: StateFlow<List<Genre>> = _genres

    /** What the lists look like: sort order, grid size and style. Each one is saved the moment it changes. */
    val lib = LibPrefs()

    fun refresh() {
        if (!hasPermission || loading) return
        loading = true
        viewModelScope.launch {
            val min = settings.value.minDurationSec * 1000L
            val list = withContext(Dispatchers.IO) { MediaRepository.loadSongs(getApplication<Application>(), min) }
            publish(list)
            // Favourites and playlists may mention songs that are gone now.
            PlayerHub.restore(byId)
            loading = false
            loaded = true
        }
    }

    /** The private vault: what is hidden and the PIN that opens it. */
    val vault = Vault(PlayerHub.store)
    /** Bumped whenever something is hidden or shown again, so the vault screen redraws. */
    var vaultVersion by mutableIntStateOf(0)
        private set
    private var everySong: List<Song> = emptyList()
    private var everyVideo: List<Video> = emptyList()

    private suspend fun publish(all: List<Song>) {
        everySong = all
        val hiddenIds = vault.songIds
        val hiddenFolders = vault.songFolders
        val list = if (hiddenIds.isEmpty() && hiddenFolders.isEmpty()) all else all.filter { it.id !in hiddenIds && it.folder !in hiddenFolders }
        val albums = withContext(Dispatchers.Default) { MediaRepository.albumsOf(list) }
        val artists = withContext(Dispatchers.Default) { MediaRepository.artistsOf(list, albums, lib.albumArtists.v) }
        val folders = withContext(Dispatchers.Default) { MediaRepository.foldersOf(list) }
        val genres = withContext(Dispatchers.Default) { MediaRepository.genresOf(list) }
        byId = list.associateBy { it.id }
        PlayerHub.library = byId
        _songs.value = list
        _albums.value = albums
        _artists.value = artists
        _folders.value = folders
        _genres.value = genres
    }

    /** Groups the artists again, after "Album artists" was switched. */
    fun regroupArtists() {
        _artists.value = MediaRepository.artistsOf(_songs.value, _albums.value, lib.albumArtists.v)
    }

    /** Shows a song's new tags at once; the media database catches up on its own a moment later. */
    fun songEdited(updated: Song) {
        viewModelScope.launch { publish(everySong.map { if (it.id == updated.id) updated else it }) }
    }

    /** The files are gone: take the songs out of the lists, playlists, favourites and the queue. */
    fun songsDeleted(ids: Collection<Long>) {
        val gone = ids.toSet()
        if (gone.isEmpty()) return
        savePlaylists(_playlists.value.map { p -> p.copy(songIds = p.songIds.filter { it !in gone }) })
        val favs = _favorites.value - gone
        _favorites.value = favs
        store.saveFavorites(favs)
        PlayerHub.queue().filter { it.id in gone }.map { it.index }.sortedDescending().forEach { PlayerHub.removeAt(it) }
        selected.clear()
        viewModelScope.launch {
            publish(everySong.filter { it.id !in gone })
            refresh()
        }
    }

    // -- videos ----------------------------------------------------------------------------------------------

    private val _videos = MutableStateFlow<List<Video>>(emptyList())
    val videos: StateFlow<List<Video>> = _videos
    private val _videoFolders = MutableStateFlow<List<VideoFolder>>(emptyList())
    val videoFolders: StateFlow<List<VideoFolder>> = _videoFolders
    var hasVideoPermission by mutableStateOf(false)
    var videosLoading by mutableStateOf(false)
        private set

    /** Where each video was left, for the progress bars; refreshed when the video screen is shown again. */
    private val _videoPositions = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val videoPositions: StateFlow<Map<Long, Long>> = _videoPositions
    private val _watched = MutableStateFlow<Set<Long>>(emptySet())
    val watched: StateFlow<Set<Long>> = _watched

    fun refreshVideoProgress() {
        _videoPositions.value = store.allVideoPositions()
        _watched.value = store.watchedVideos()
    }

    fun setWatched(ids: Collection<Long>, watched: Boolean) {
        store.setWatched(ids, watched)
        _watched.value = store.watchedVideos()
    }

    fun refreshVideos() {
        if (!hasVideoPermission || videosLoading) return
        videosLoading = true
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { MediaRepository.loadVideos(getApplication<Application>()) }
            everyVideo = all
            publishVideos()
            refreshVideoProgress()
            videosLoading = false
        }
    }

    private fun publishVideos() {
        val hiddenIds = vault.videoIds
        val hiddenFolders = vault.videoFolders
        val list = everyVideo.filter { it.id !in hiddenIds && it.folder !in hiddenFolders }
        _videos.value = list
        _videoFolders.value = MediaRepository.videoFoldersOf(list)
    }

    // -- private vault -----------------------------------------------------------------------------------------

    /** Set while a PIN is being made first, because something was hidden before there was one. Runs when it is made. */
    var pinCreateThen by mutableStateOf<(() -> Unit)?>(null)

    /** Hiding needs a PIN to exist, so the person is asked to make one the first time. */
    fun withVault(action: () -> Unit) {
        if (vault.hasPin()) action() else pinCreateThen = action
    }

    private fun toast(msg: String) {
        android.widget.Toast.makeText(getApplication<Application>(), msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun vaultChanged() {
        vaultVersion++
        publishVideos()
        viewModelScope.launch { publish(everySong) }
    }

    fun hideSongs(songs: List<Song>) {
        vault.songIds = vault.songIds + songs.map { it.id }
        selected.clear()
        vaultChanged()
        toast(if (songs.size == 1) "Hidden. It is in the private vault now." else "${songs.size} songs hidden in the private vault")
    }

    fun hideVideos(videos: List<Video>) {
        vault.videoIds = vault.videoIds + videos.map { it.id }
        vaultChanged()
        toast(if (videos.size == 1) "Hidden. It is in the private vault now." else "${videos.size} videos hidden in the private vault")
    }

    fun hideSongFolder(path: String) {
        vault.songFolders = vault.songFolders + path
        vaultChanged()
        toast("Folder hidden in the private vault")
    }

    fun hideVideoFolder(path: String) {
        vault.videoFolders = vault.videoFolders + path
        vaultChanged()
        toast("Folder hidden in the private vault")
    }

    fun unhideSongs(ids: Collection<Long>) { vault.songIds = vault.songIds - ids.toSet(); vaultChanged() }
    fun unhideVideos(ids: Collection<Long>) { vault.videoIds = vault.videoIds - ids.toSet(); vaultChanged() }
    fun unhideSongFolder(path: String) { vault.songFolders = vault.songFolders - path; vaultChanged() }
    fun unhideVideoFolder(path: String) { vault.videoFolders = vault.videoFolders - path; vaultChanged() }

    fun resetVault() { vault.reset(); vaultChanged() }

    /** Songs hidden one by one (those inside a hidden folder are listed with the folder). */
    fun vaultSongs(): List<Song> {
        val ids = vault.songIds
        val folders = vault.songFolders
        return everySong.filter { it.id in ids && it.folder !in folders }.sortedBy { it.title.lowercase() }
    }

    fun vaultVideos(): List<Video> {
        val ids = vault.videoIds
        val folders = vault.videoFolders
        return everyVideo.filter { it.id in ids && it.folder !in folders }.sortedBy { it.title.lowercase() }
    }

    fun vaultSongFolders(): List<Folder> = MediaRepository.foldersOf(everySong.filter { it.folder in vault.songFolders })
    fun vaultVideoFolders(): List<VideoFolder> = MediaRepository.videoFoldersOf(everyVideo.filter { it.folder in vault.videoFolders })

    // -- settings --------------------------------------------------------------------------------------------

    val settings = MutableStateFlow(store.loadSettings())

    fun updateSettings(change: (Settings) -> Settings) {
        val n = change(settings.value)
        settings.value = n
        store.saveSettings(n)
        PlayerHub.applySettings(n)
    }

    fun setMinDuration(sec: Int) {
        updateSettings { it.copy(minDurationSec = sec) }
        refresh()
    }

    // -- favourites ------------------------------------------------------------------------------------------

    private val _favorites = MutableStateFlow(store.loadFavorites())
    val favorites: StateFlow<Set<Long>> = _favorites

    fun toggleFavorite(id: Long) {
        if (id < 0) return
        val n = if (id in _favorites.value) _favorites.value - id else _favorites.value + id
        _favorites.value = n
        store.saveFavorites(n)
    }

    // -- playlists -------------------------------------------------------------------------------------------

    private val _playlists = MutableStateFlow(store.loadPlaylists())
    val playlists: StateFlow<List<Playlist>> = _playlists

    private fun savePlaylists(list: List<Playlist>) {
        _playlists.value = list
        store.savePlaylists(list)
    }

    fun createPlaylist(name: String, songIds: List<Long> = emptyList()): Long {
        val id = System.currentTimeMillis()
        savePlaylists(_playlists.value + Playlist(id, name.trim().ifBlank { "New playlist" }, songIds))
        return id
    }

    fun addToPlaylist(playlistId: Long, ids: List<Long>) {
        savePlaylists(_playlists.value.map { p ->
            if (p.id != playlistId) p else p.copy(songIds = p.songIds + ids.filter { it !in p.songIds })
        })
    }

    fun removeFromPlaylist(playlistId: Long, songId: Long) {
        savePlaylists(_playlists.value.map { p ->
            if (p.id != playlistId) p else p.copy(songIds = p.songIds - songId)
        })
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        savePlaylists(_playlists.value.map { p -> if (p.id == playlistId) p.copy(name = name.trim().ifBlank { p.name }) else p })
    }

    fun deletePlaylist(playlistId: Long) {
        savePlaylists(_playlists.value.filter { it.id != playlistId })
    }

    /** Keeps the current queue as a playlist, so a good mix is not lost when something else starts. */
    fun saveQueueAsPlaylist(name: String): Long? {
        val ids = PlayerHub.queue().map { it.id }.filter { it >= 0 }
        if (ids.isEmpty()) return null
        return createPlaylist(name, ids)
    }

    fun playlistSongs(p: Playlist): List<Song> = p.songIds.mapNotNull { byId[it] }

    // -- smart lists -----------------------------------------------------------------------------------------

    fun smartSongs(kind: SmartKind): List<Song> {
        val stats = PlayerHub.stats.value
        return when (kind) {
            SmartKind.Favorites -> _songs.value.filter { it.id in _favorites.value }
            SmartKind.RecentlyAdded -> _songs.value.sortedByDescending { it.dateAdded }.take(100)
            SmartKind.MostPlayed -> _songs.value.filter { (stats.counts[it.id] ?: 0) > 0 }
                .sortedByDescending { stats.counts[it.id] ?: 0 }.take(100)
            SmartKind.RecentlyPlayed -> stats.recents.mapNotNull { byId[it] }
        }
    }

    /** [reverse] flips the natural order of the chosen sort (A to Z, newest first, longest first...). */
    fun sorted(list: List<Song>, sort: SongSort, reverse: Boolean = false, skipFillers: Boolean = false): List<Song> {
        val counts = PlayerHub.stats.value.counts
        fun k(s: String) = sortKey(s, skipFillers)
        val out = when (sort) {
            SongSort.Title -> list.sortedBy { k(it.title) }
            SongSort.Artist -> list.sortedWith(compareBy({ k(it.artist) }, { k(it.title) }))
            SongSort.Album -> list.sortedWith(compareBy({ k(it.album) }, { it.track }))
            SongSort.Recent -> list.sortedByDescending { it.dateAdded }
            SongSort.Longest -> list.sortedByDescending { it.durationMs }
            SongSort.MostPlayed -> list.sortedByDescending { counts[it.id] ?: 0 }
            SongSort.Year -> list.sortedWith(compareBy({ it.year }, { k(it.title) }))
        }
        return if (reverse) out.reversed() else out
    }

    fun sortedAlbums(list: List<Album>, sort: AlbumSort, reverse: Boolean, skipFillers: Boolean): List<Album> {
        fun k(s: String) = sortKey(s, skipFillers)
        val out = when (sort) {
            AlbumSort.Title -> list.sortedBy { k(it.title) }
            AlbumSort.Artist -> list.sortedWith(compareBy({ k(it.artist) }, { k(it.title) }))
            AlbumSort.Year -> list.sortedWith(compareBy({ it.year }, { k(it.title) }))
            AlbumSort.Recent -> list.sortedByDescending { a -> a.songs.maxOfOrNull { it.dateAdded } ?: 0L }
            AlbumSort.Count -> list.sortedByDescending { it.songs.size }
        }
        return if (reverse) out.reversed() else out
    }

    fun sortedArtists(list: List<Artist>, sort: ArtistSort, reverse: Boolean, skipFillers: Boolean): List<Artist> {
        val out = when (sort) {
            ArtistSort.Name -> list.sortedBy { sortKey(it.name, skipFillers) }
            ArtistSort.Albums -> list.sortedByDescending { it.albums.size }
            ArtistSort.Count -> list.sortedByDescending { it.songs.size }
        }
        return if (reverse) out.reversed() else out
    }

    // -- searches --------------------------------------------------------------------------------------------

    private val _searches = MutableStateFlow(store.loadSearches())
    val searches: StateFlow<List<String>> = _searches

    fun rememberSearch(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        val n = (listOf(t) + _searches.value.filter { !it.equals(t, true) }).take(8)
        _searches.value = n
        store.saveSearches(n)
    }

    fun clearSearches() {
        _searches.value = emptyList()
        store.saveSearches(emptyList())
    }

    // -- lyrics ----------------------------------------------------------------------------------------------

    var lyricsVersion by mutableIntStateOf(0)
        private set

    fun lyrics(songId: Long): String? {
        val v = lyricsVersion // read so a screen showing lyrics redraws after a save
        return if (v >= 0) store.lyrics(songId) else null
    }

    fun saveLyrics(songId: Long, text: String?) {
        store.setLyrics(songId, text)
        lyricsVersion++
    }

    // -- navigation and sheets -------------------------------------------------------------------------------

    /** 0 Home, 1 Music, 2 Videos, 3 Mix. Search and settings are pages above these, opened from the top bar. */
    var tab by mutableIntStateOf(0)
    val stack = mutableStateListOf<Route>()
    var nowPlayingOpen by mutableStateOf(false)
    var queueOpen by mutableStateOf(false)
    var sleepOpen by mutableStateOf(false)

    // -- picking several songs ---------------------------------------------------------------------------------

    /** Ids of the songs ticked after a long press. While any are ticked, rows toggle instead of playing. */
    val selected = mutableStateListOf<Long>()
    val selecting: Boolean get() = selected.isNotEmpty()
    private var selectPool: List<Song> = emptyList()
    /** The playlist the picked songs come from, so they can be taken out of it. */
    var selectPlaylist by mutableStateOf<Long?>(null)
        private set

    fun beginSelect(first: Song, pool: List<Song>, playlistId: Long? = null) {
        selectPool = pool
        selectPlaylist = playlistId
        selected.clear()
        selected.add(first.id)
    }

    fun toggleSelect(id: Long) {
        if (id in selected) selected.remove(id) else selected.add(id)
    }

    fun selectAll() {
        selected.clear()
        selected.addAll(selectPool.map { it.id })
    }

    fun clearSelection() {
        selected.clear()
    }

    /** The picked songs, in the order of the list they were picked from. */
    fun selectedSongs(): List<Song> = selectPool.filter { it.id in selected }

    var tagSong by mutableStateOf<Song?>(null)
    var deleteSongs by mutableStateOf<List<Song>?>(null)

    var actionSong by mutableStateOf<Song?>(null)
    /** Set when the song menu was opened from a playlist page, so it can offer to remove the song. */
    var actionPlaylist by mutableStateOf<Long?>(null)
    var playlistTarget by mutableStateOf<List<Song>?>(null)
    var infoSong by mutableStateOf<Song?>(null)
    var renameSong by mutableStateOf<Song?>(null)
    var lyricsEditSong by mutableStateOf<Song?>(null)
    var newPlaylistFor by mutableStateOf<List<Long>?>(null)
    var renamePlaylistId by mutableStateOf<Long?>(null)
    var deletePlaylistId by mutableStateOf<Long?>(null)

    /** Scroll positions live here, so a list is where you left it after you open something and come back. */
    private val listStates = HashMap<String, androidx.compose.foundation.lazy.LazyListState>()
    private val gridStates = HashMap<String, androidx.compose.foundation.lazy.grid.LazyGridState>()
    fun listState(key: String) = listStates.getOrPut(key) { androidx.compose.foundation.lazy.LazyListState() }
    fun gridState(key: String) = gridStates.getOrPut(key) { androidx.compose.foundation.lazy.grid.LazyGridState() }

    /** The page of the Library (Songs, Albums, ...) that was open. */
    var libraryPage by mutableIntStateOf(0)

    fun go(route: Route) {
        selected.clear()
        stack.add(route)
    }

    fun back(): Boolean {
        selected.clear()
        if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        return false
    }

    fun selectTab(i: Int) {
        selected.clear()
        stack.clear()
        tab = i
    }

    // -- playing ---------------------------------------------------------------------------------------------

    fun play(list: List<Song>, index: Int, from: String) = PlayerHub.playSongs(list, index, from = from)

    fun shuffle(list: List<Song>, from: String) = PlayerHub.shuffleAll(list, from)

    fun share(song: Song) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = song.mime
            putExtra(Intent.EXTRA_STREAM, song.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Share ${song.title}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        getApplication<Application>().startActivity(chooser)
    }
}

/** Saved choices for how the Music lists look. */
class LibPrefs {
    val songRev = BoolPref("lib_song_rev", false)
    val skipFillers = BoolPref("lib_skip_fillers", false)
    val albumSort = IntPref("lib_album_sort", 0)
    val albumRev = BoolPref("lib_album_rev", false)
    val albumCols = IntPref("lib_album_cols", 2)
    val albumRound = BoolPref("lib_album_round", false)
    val albumList = BoolPref("lib_album_list", !PlayerHub.store.getBool("s_grid", true))
    val artistSort = IntPref("lib_artist_sort", 0)
    val artistRev = BoolPref("lib_artist_rev", false)
    val artistCols = IntPref("lib_artist_cols", 3)
    val artistRound = BoolPref("lib_artist_round", false)
    val artistList = BoolPref("lib_artist_list", false)
    val albumArtists = BoolPref("lib_album_artists", false)
}

private val fillerWords = Regex("^(the|an|a)\\s+")

/** What a name is sorted by. With [skipFillers] "The Weeknd" files under W and "(Intro)" under I. */
fun sortKey(text: String, skipFillers: Boolean): String {
    var t = text.trim().lowercase()
    if (skipFillers) {
        t = t.trimStart { !it.isLetterOrDigit() }
        t = fillerWords.replaceFirst(t, "")
    }
    return t
}
