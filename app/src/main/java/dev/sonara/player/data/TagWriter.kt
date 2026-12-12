package dev.sonara.player.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/** What the tag editor shows and saves. A blank field removes that tag from the file. */
data class Tags(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: String,
    val track: String,
) {
    companion object {
        fun of(s: Song) = Tags(
            title = s.title,
            artist = s.artist.takeIf { it != UNKNOWN_ARTIST }.orEmpty(),
            album = s.album.takeIf { it != UNKNOWN_ALBUM }.orEmpty(),
            albumArtist = s.albumArtist,
            genre = s.genre,
            year = s.year.takeIf { it > 0 }?.toString().orEmpty(),
            track = s.track.takeIf { it > 0 }?.toString().orEmpty(),
        )
    }
}

/**
 * Writes tags into the audio file itself (MP3, M4A, FLAC, OGG, WAV...), so other apps see them too.
 * The file is edited as a copy and checked by reading it back. The original is only replaced after that,
 * and it is put back if replacing fails halfway.
 */
object TagWriter {

    /** @throws Exception when the file cannot be read or written, with the file left as it was. */
    fun write(ctx: Context, song: Song, t: Tags) {
        runCatching { Logger.getLogger("org.jaudiotagger").level = Level.OFF }
        val ext = song.fileName.substringAfterLast('.', "mp3")
        val original = File(ctx.cacheDir, "tag_${song.id}_orig.$ext")
        val edited = File(ctx.cacheDir, "tag_${song.id}_new.$ext")
        try {
            ctx.contentResolver.openInputStream(song.uri)!!.use { i -> original.outputStream().use { o -> i.copyTo(o) } }
            original.copyTo(edited, overwrite = true)

            val file = AudioFileIO.read(edited)
            val tag = file.tagOrCreateAndSetDefault
            put(tag, FieldKey.TITLE, t.title)
            put(tag, FieldKey.ARTIST, t.artist)
            put(tag, FieldKey.ALBUM, t.album)
            put(tag, FieldKey.ALBUM_ARTIST, t.albumArtist)
            put(tag, FieldKey.GENRE, t.genre)
            put(tag, FieldKey.YEAR, t.year.filter { it.isDigit() }.take(4))
            put(tag, FieldKey.TRACK, t.track.filter { it.isDigit() }.take(4))
            file.commit()

            // Read it back before touching the real file.
            val check = AudioFileIO.read(edited).tag
            require(edited.length() > 0 && check != null && check.getFirst(FieldKey.TITLE) == t.title.trim()) { "The edited copy did not check out" }

            try {
                ctx.contentResolver.openOutputStream(song.uri, "wt")!!.use { out -> edited.inputStream().use { it.copyTo(out) } }
            } catch (e: Throwable) {
                // Put the old bytes back if the file was opened (and emptied) before the failure.
                runCatching { ctx.contentResolver.openOutputStream(song.uri, "wt")?.use { out -> original.inputStream().use { it.copyTo(out) } } }
                throw e
            }
        } finally {
            original.delete()
            edited.delete()
        }
    }

    private fun put(tag: Tag, key: FieldKey, value: String) {
        val v = value.trim()
        if (v.isEmpty()) {
            runCatching { tag.deleteField(key) }
        } else {
            tag.setField(key, v)
        }
    }

    /**
     * Tells Android's media database about the changed file, so lists, albums and artists show the new tags.
     * [done] runs on a background thread when the scan is over (or could not start).
     */
    fun rescan(ctx: Context, song: Song, t: Tags, done: () -> Unit) {
        // These columns can be set directly; the rescan below fills in the rest from the file.
        runCatching {
            val v = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, t.title.trim())
                t.year.toIntOrNull()?.let { put(MediaStore.Audio.Media.YEAR, it) }
                t.track.toIntOrNull()?.let { put(MediaStore.Audio.Media.TRACK, it) }
            }
            ctx.contentResolver.update(song.uri, v, null, null)
        }
        val root = Environment.getExternalStorageDirectory().path
        val path = if (Build.VERSION.SDK_INT >= 29) "$root/${song.folder}/${song.fileName}" else "${song.folder}/${song.fileName}"
        try {
            MediaScannerConnection.scanFile(ctx, arrayOf(path), arrayOf(song.mime)) { _, _ -> done() }
        } catch (_: Throwable) {
            done()
        }
    }
}
