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
import dev.sonara.player.data.Folder
import dev.sonara.player.data.MediaRepository
import dev.sonara.player.data.Playlist
import dev.sonara.player.data.Settings
import dev.sonara.player.data.Song
import dev.sonara.player.data.SongSort
import dev.sonara.player.data.Video
import dev.sonara.player.data.VideoFolder
import dev.sonara.player.player.PlayerHub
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
    data class VideoFolderPage(val path: String) : Route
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

    fun refresh() {
        if (!hasPermission || loading) return
        loading = true
        viewModelScope.launch {
            val min = settings.value.minDurationSec * 1000L
            val list = withContext(Dispatchers.IO) { MediaRepository.loadSongs(getApplication<Application>(), min) }
            val albums = withContext(Dispatchers.Default) { MediaRepository.albumsOf(list) }
            val artists = withContext(Dispatchers.Default) { MediaRepository.artistsOf(list, albums) }
            val folders = withContext(Dispatchers.Default) { MediaRepository.foldersOf(list) }
            byId = list.associateBy { it.id }
            PlayerHub.library = byId
            _songs.value = list
            _albums.value = albums
            _artists.value = artists
            _folders.value = folders
            // Favourites and playlists may mention songs that are gone now.
            PlayerHub.restore(byId)
            loading = false
            loaded = true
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
            val list = withContext(Dispatchers.IO) { MediaRepository.loadVideos(getApplication<Application>()) }
            val folders = withContext(Dispatchers.Default) { MediaRepository.videoFoldersOf(list) }
            _videos.value = list
            _videoFolders.value = folders
            refreshVideoProgress()
            videosLoading = false
        }
    }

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

    fun sorted(list: List<Song>, sort: SongSort): List<Song> {
        val counts = PlayerHub.stats.value.counts
        return when (sort) {
            SongSort.Title -> list.sortedBy { it.title.lowercase() }
            SongSort.Artist -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SongSort.Album -> list.sortedWith(compareBy({ it.album.lowercase() }, { it.track }))
            SongSort.Recent -> list.sortedByDescending { it.dateAdded }
            SongSort.Longest -> list.sortedByDescending { it.durationMs }
            SongSort.MostPlayed -> list.sortedByDescending { counts[it.id] ?: 0 }
        }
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
        stack.add(route)
    }

    fun back(): Boolean {
        if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        return false
    }

    fun selectTab(i: Int) {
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
