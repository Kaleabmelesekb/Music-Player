package dev.sonara.player.ui

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.sonara.player.MusicViewModel
import dev.sonara.player.data.Song
import dev.sonara.player.data.TagWriter
import dev.sonara.player.data.Tags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android asks the person before an app changes or deletes music it did not create. This holds the question,
 * which comes back as an activity result, and carries on with whatever was waiting for the answer.
 */
class MediaAccess(private val ctx: Context) {
    internal var launcher: ManagedActivityResultLauncher<IntentSenderRequest, ActivityResult>? = null
    private var waiting: ((Boolean) -> Unit)? = null

    internal fun answer(ok: Boolean) {
        val w = waiting
        waiting = null
        w?.invoke(ok)
    }

    fun ask(sender: IntentSender, then: (Boolean) -> Unit) {
        waiting = then
        val l = launcher
        if (l == null) answer(false) else l.launch(IntentSenderRequest.Builder(sender).build())
    }

    /** Android 11 and later: one system question covers all the files. Earlier versions ask when a write fails. */
    fun allowWrite(uris: List<Uri>, then: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT >= 30) ask(MediaStore.createWriteRequest(ctx.contentResolver, uris).intentSender, then) else then(true)
    }

    fun delete(uris: List<Uri>, then: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT >= 30) {
            ask(MediaStore.createDeleteRequest(ctx.contentResolver, uris).intentSender, then)
        } else {
            deleteOld(uris, then)
        }
    }

    private fun deleteOld(rest: List<Uri>, then: (Boolean) -> Unit) {
        if (rest.isEmpty()) { then(true); return }
        try {
            ctx.contentResolver.delete(rest.first(), null, null)
            deleteOld(rest.drop(1), then)
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
                ask(e.userAction.actionIntent.intentSender) { ok -> if (ok) deleteOld(rest, then) else then(false) }
            } else {
                then(false)
            }
        }
    }
}

@Composable
fun rememberMediaAccess(): MediaAccess {
    val ctx = LocalContext.current
    val access = remember { MediaAccess(ctx) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        access.answer(r.resultCode == Activity.RESULT_OK)
    }
    access.launcher = launcher
    return access
}

@Composable
fun DeleteSongsDialog(vm: MusicViewModel, access: MediaAccess, songs: List<Song>) {
    val ctx = LocalContext.current
    var working by remember { mutableStateOf(false) }
    val what = if (songs.size == 1) "“${songs[0].title}”" else "${songs.size} songs"
    AlertDialog(
        onDismissRequest = { if (!working) vm.deleteSongs = null },
        icon = { Icon(Icons.Rounded.Delete, null) },
        title = { Text("Delete $what?") },
        text = {
            Text(
                (if (songs.size == 1) "The file is" else "The files are") +
                    " removed from your phone for good. This can't be undone.",
            )
        },
        confirmButton = {
            TextButton(
                enabled = !working,
                onClick = {
                    working = true
                    access.delete(songs.map { it.uri }) { ok ->
                        vm.deleteSongs = null
                        if (ok) {
                            vm.songsDeleted(songs.map { it.id })
                            Toast.makeText(ctx, if (songs.size == 1) "Deleted" else "Deleted ${songs.size} songs", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(ctx, "Nothing was deleted", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            ) { Text(if (working) "Waiting…" else "Delete") }
        },
        dismissButton = { TextButton(enabled = !working, onClick = { vm.deleteSongs = null }) { Text("Cancel") } },
    )
}

@Composable
fun TagEditorDialog(vm: MusicViewModel, access: MediaAccess, song: Song) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = remember(song.id) { Tags.of(song) }
    var title by remember(song.id) { mutableStateOf(start.title) }
    var artist by remember(song.id) { mutableStateOf(start.artist) }
    var album by remember(song.id) { mutableStateOf(start.album) }
    var albumArtist by remember(song.id) { mutableStateOf(start.albumArtist) }
    var genre by remember(song.id) { mutableStateOf(start.genre) }
    var year by remember(song.id) { mutableStateOf(start.year) }
    var track by remember(song.id) { mutableStateOf(start.track) }
    var working by remember { mutableStateOf(false) }

    fun finish(msg: String) {
        working = false
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    fun save() {
        val tags = Tags(title.trim(), artist.trim(), album.trim(), albumArtist.trim(), genre.trim(), year.trim(), track.trim())
        working = true
        fun attempt() {
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { TagWriter.write(ctx, song, tags) } }
                val err = result.exceptionOrNull()
                when {
                    err == null -> {
                        vm.songEdited(
                            song.copy(
                                title = tags.title.ifBlank { song.title },
                                artist = tags.artist.ifBlank { song.artist },
                                album = tags.album.ifBlank { song.album },
                                albumArtist = tags.albumArtist, genre = tags.genre,
                                year = tags.year.toIntOrNull() ?: 0, track = tags.track.toIntOrNull() ?: 0,
                            ),
                        )
                        val main = android.os.Handler(android.os.Looper.getMainLooper())
                        withContext(Dispatchers.IO) { TagWriter.rescan(ctx, song, tags) { main.post { vm.refresh() } } }
                        vm.tagSong = null
                        Toast.makeText(ctx, "Tags saved", Toast.LENGTH_SHORT).show()
                    }
                    Build.VERSION.SDK_INT >= 29 && err is RecoverableSecurityException ->
                        access.ask(err.userAction.actionIntent.intentSender) { ok -> if (ok) attempt() else finish("Not allowed") }
                    else -> finish("Could not change the tags of this file: ${err.message ?: err.javaClass.simpleName}")
                }
            }
        }
        // Android 11 and later wants one yes before the file is written.
        access.allowWrite(listOf(song.uri)) { ok -> if (ok) attempt() else finish("Not allowed") }
    }

    AlertDialog(
        onDismissRequest = { if (!working) vm.tagSong = null },
        title = { Text("Edit tags") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !working)
                OutlinedTextField(artist, { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !working)
                OutlinedTextField(album, { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !working)
                OutlinedTextField(albumArtist, { albumArtist = it }, label = { Text("Album artist") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !working)
                OutlinedTextField(genre, { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !working)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        year, { year = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Year") }, singleLine = true,
                        modifier = Modifier.weight(1f), enabled = !working,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        track, { track = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Track no.") }, singleLine = true,
                        modifier = Modifier.weight(1f), enabled = !working,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                Text(
                    "The tags are written into the file, so other apps see them too. Empty fields are removed.",
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(enabled = !working && title.isNotBlank(), onClick = { save() }) { Text(if (working) "Saving…" else "Save") } },
        dismissButton = { TextButton(enabled = !working, onClick = { vm.tagSong = null }) { Text("Cancel") } },
    )
}
