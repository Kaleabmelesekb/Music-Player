package dev.sonara.player.data

import android.content.Context
import android.os.Build
import android.provider.MediaStore

/** Reads the device's music from MediaStore and groups it into albums, artists and folders. */
object MediaRepository {

    fun loadSongs(context: Context, minDurationMs: Long): List<Song> {
        val a = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Audio.Media.RELATIVE_PATH)
            else add(@Suppress("DEPRECATION") MediaStore.Audio.Media.DATA)
            // Album artist and genre are columns of the media database from Android 11.
            if (Build.VERSION.SDK_INT >= 30) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf(minDurationMs.toString())
        val out = ArrayList<Song>()
        context.contentResolver.query(a, projection, selection, args, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")
            ?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val iAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val iMime = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val iPath = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                else c.getColumnIndexOrThrow(@Suppress("DEPRECATION") MediaStore.Audio.Media.DATA)
                val iAlbumArtist = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST) else -1
                val iGenre = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
                while (c.moveToNext()) {
                    val file = c.getString(iName) ?: ""
                    val rawPath = c.getString(iPath) ?: ""
                    val folder = if (Build.VERSION.SDK_INT >= 29) rawPath.trimEnd('/')
                    else rawPath.substringBeforeLast('/', "")
                    out += Song(
                        id = c.getLong(iId),
                        title = c.getString(iTitle)?.takeIf { it.isNotBlank() } ?: file.substringBeforeLast('.'),
                        artist = clean(c.getString(iArtist), UNKNOWN_ARTIST),
                        album = clean(c.getString(iAlbum), UNKNOWN_ALBUM),
                        albumId = c.getLong(iAlbumId),
                        durationMs = c.getLong(iDur),
                        track = c.getInt(iTrack) % 1000,
                        year = c.getInt(iYear),
                        dateAdded = c.getLong(iAdded),
                        size = c.getLong(iSize),
                        folder = folder.ifBlank { "Music" },
                        fileName = file,
                        mime = c.getString(iMime) ?: "audio/*",
                        albumArtist = if (iAlbumArtist >= 0) clean(c.getString(iAlbumArtist), "") else "",
                        genre = if (iGenre >= 0) clean(c.getString(iGenre), "") else "",
                    )
                }
            }
        return out
    }

    private fun clean(raw: String?, fallback: String): String {
        val s = raw?.trim().orEmpty()
        return if (s.isEmpty() || s == "<unknown>") fallback else s
    }

    fun albumsOf(songs: List<Song>): List<Album> =
        songs.groupBy { it.albumId to it.album }.map { (key, list) ->
            val tracks = list.sortedWith(compareBy({ it.track }, { it.title.lowercase() }))
            Album(
                id = key.first,
                title = key.second,
                artist = list.firstOrNull { it.albumArtist.isNotBlank() }?.albumArtist
                    ?: list.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key ?: UNKNOWN_ARTIST,
                year = list.maxOf { it.year },
                songs = tracks,
            )
        }.sortedBy { it.title.lowercase() }

    /** With [byAlbumArtist] a song belongs to its album's artist, so "Song feat. Someone" stays with the album. */
    fun artistsOf(songs: List<Song>, albums: List<Album>, byAlbumArtist: Boolean = false): List<Artist> {
        fun key(s: Song) = if (byAlbumArtist && s.albumArtist.isNotBlank()) s.albumArtist else s.artist
        return songs.groupBy { key(it) }.map { (name, list) ->
            Artist(
                name = name,
                albums = albums.filter { al -> al.songs.any { key(it) == name } },
                songs = list.sortedWith(compareBy({ it.album.lowercase() }, { it.track })),
            )
        }.sortedBy { it.name.lowercase() }
    }

    fun genresOf(songs: List<Song>): List<Genre> =
        songs.groupBy { it.genre.ifBlank { "Unknown genre" } }.map { (name, list) ->
            Genre(name, list.sortedBy { it.title.lowercase() })
        }.sortedBy { it.name.lowercase() }

    fun foldersOf(songs: List<Song>): List<Folder> =
        songs.groupBy { it.folder }.map { (path, list) ->
            Folder(path, path.substringAfterLast('/').ifBlank { path }, list.sortedBy { it.title.lowercase() })
        }.sortedBy { it.name.lowercase() }

    fun loadVideos(context: Context): List<Video> {
        val v = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Video.Media.RELATIVE_PATH)
            else add(@Suppress("DEPRECATION") MediaStore.Video.Media.DATA)
        }.toTypedArray()
        val out = ArrayList<Video>()
        context.contentResolver.query(v, projection, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val iName = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val iW = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val iH = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val iMime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val iPath = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndexOrThrow(MediaStore.Video.Media.RELATIVE_PATH)
            else c.getColumnIndexOrThrow(@Suppress("DEPRECATION") MediaStore.Video.Media.DATA)
            while (c.moveToNext()) {
                val file = c.getString(iName) ?: ""
                val raw = c.getString(iPath) ?: ""
                val folder = if (Build.VERSION.SDK_INT >= 29) raw.trimEnd('/') else raw.substringBeforeLast('/', "")
                out += Video(
                    id = c.getLong(iId),
                    title = c.getString(iTitle)?.takeIf { it.isNotBlank() } ?: file.substringBeforeLast('.'),
                    durationMs = c.getLong(iDur),
                    size = c.getLong(iSize),
                    width = c.getInt(iW),
                    height = c.getInt(iH),
                    dateAdded = c.getLong(iAdded),
                    folder = folder.ifBlank { "Videos" },
                    mime = c.getString(iMime) ?: "video/*",
                )
            }
        }
        return out
    }

    fun videoFoldersOf(videos: List<Video>): List<VideoFolder> =
        videos.groupBy { it.folder }.map { (path, list) ->
            VideoFolder(path, path.substringAfterLast('/').ifBlank { path }, list.sortedBy { it.title.lowercase() })
        }.sortedBy { it.name.lowercase() }
}
