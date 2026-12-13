package dev.sonara.player.ui

import android.app.Activity
import android.content.ContentValues
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.data.Lrc
import dev.sonara.player.data.LyricsFetcher
import dev.sonara.player.data.Song
import dev.sonara.player.player.PlayerHub
import kotlinx.coroutines.launch

/** Every sheet and dialog in the app lives here, driven by fields on the view model. */
@Composable
fun Sheets(vm: MusicViewModel) {
    val access = rememberMediaAccess()
    vm.pinCreateThen?.let { then ->
        PinCreateDialog(
            "Make a PIN",
            onDone = { pin -> vm.vault.setPin(pin); vm.pinCreateThen = null; then() },
            onDismiss = { vm.pinCreateThen = null },
        )
    }
    vm.tagSong?.let { TagEditorDialog(vm, access, it) }
    vm.deleteSongs?.let { DeleteSongsDialog(vm, access, it) }
    vm.actionSong?.let { SongActionsSheet(vm, it) }
    if (vm.queueOpen) QueueSheet(vm)
    if (vm.sleepOpen) SleepDialog(vm)
    vm.playlistTarget?.let { PlaylistPicker(vm, it) }
    vm.newPlaylistFor?.let { NewPlaylistDialog(vm, it) }
    vm.renamePlaylistId?.let { RenamePlaylistDialog(vm, it) }
    vm.deletePlaylistId?.let { DeletePlaylistDialog(vm, it) }
    vm.infoSong?.let { SongInfoDialog(it) { vm.infoSong = null } }
    vm.renameSong?.let { RenameSongDialog(vm, it) }
    vm.lyricsEditSong?.let { LyricsEditor(vm, it) }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongActionsSheet(vm: MusicViewModel, song: Song) {
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val fav = song.id in favs
    val playlistId = vm.actionPlaylist
    val close = { vm.actionSong = null; vm.actionPlaylist = null }
    ModalBottomSheet(onDismissRequest = { close() }) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.id, song.albumId, Modifier.size(56.dp), size = 160, seed = song.album)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        song.artist, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            ActionRow(Icons.Rounded.SkipNext, "Play next", { PlayerHub.playNext(song); close() })
            ActionRow(Icons.Rounded.QueueMusic, "Add to queue", { PlayerHub.addToQueue(listOf(song)); close() })
            ActionRow(Icons.Rounded.PlaylistAdd, "Add to playlist", { close(); vm.playlistTarget = listOf(song) })
            if (playlistId != null) {
                ActionRow(Icons.Rounded.PlaylistRemove, "Remove from this playlist", { vm.removeFromPlaylist(playlistId, song.id); close() })
            }
            ActionRow(
                if (fav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                if (fav) "Remove from favorites" else "Add to favorites",
                { vm.toggleFavorite(song.id); close() },
                tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionRow(Icons.Rounded.Album, "Go to album", {
                close(); vm.nowPlayingOpen = false; vm.go(Route.AlbumPage(song.albumId, song.album))
            })
            ActionRow(Icons.Rounded.Person, "Go to artist", {
                close(); vm.nowPlayingOpen = false; vm.go(Route.ArtistPage(song.artist))
            })
            ActionRow(Icons.Rounded.VisibilityOff, "Hide in private vault", { close(); vm.withVault { vm.hideSongs(listOf(song)) } })
            ActionRow(Icons.Rounded.Edit, "Edit tags", { close(); vm.tagSong = song })
            ActionRow(Icons.Rounded.DriveFileRenameOutline, "Rename", { close(); vm.renameSong = song })
            ActionRow(Icons.Rounded.Lyrics, "Lyrics", { close(); vm.lyricsEditSong = song })
            ActionRow(Icons.Rounded.Share, "Share", { close(); vm.share(song) })
            ActionRow(Icons.Rounded.Info, "Song info", { close(); vm.infoSong = song })
            ActionRow(
                Icons.Rounded.Delete, "Delete from device", { close(); vm.deleteSongs = listOf(song) },
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(vm: MusicViewModel) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val entries = remember(ui.queueVersion, ui.queueSize) { PlayerHub.queue() }
    val state = rememberLazyListState()
    LaunchedEffect(Unit) { if (ui.currentIndex > 0) state.scrollToItem((ui.currentIndex - 1).coerceAtLeast(0)) }
    ModalBottomSheet(onDismissRequest = { vm.queueOpen = false }) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Queue", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${entries.size} songs" + if (ui.source.isNotBlank()) " · from ${ui.source}" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { vm.queueOpen = false; vm.newPlaylistFor = entries.map { it.id }.filter { it >= 0 } }, enabled = entries.isNotEmpty()) { Text("Save") }
                TextButton(onClick = { PlayerHub.clearQueue(); vm.queueOpen = false }, enabled = entries.isNotEmpty()) { Text("Clear") }
            }
            LazyColumn(state = state, modifier = Modifier.heightIn(max = 520.dp)) {
                itemsIndexed(entries, key = { i, e -> "${e.id}-$i" }) { _, e ->
                    val current = e.index == ui.currentIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { PlayerHub.jumpTo(e.index) }
                            .padding(start = 24.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(e.id, e.albumId, Modifier.size(56.dp), size = 200, shape = RoundedCornerShape(8.dp), seed = e.artist)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                e.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (current) {
                            EqBars(ui.isPlaying, MaterialTheme.colorScheme.primary, Modifier.size(16.dp))
                        } else {
                            IconButton(onClick = { PlayerHub.moveUpNext(e.index) }) {
                                Icon(Icons.Rounded.SkipNext, "Play next", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { PlayerHub.removeAt(e.index) }) {
                            Icon(Icons.Rounded.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SleepDialog(vm: MusicViewModel) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val close = { vm.sleepOpen = false }
    AlertDialog(
        onDismissRequest = { close() },
        icon = { Icon(Icons.Rounded.Timer, null) },
        title = { Text("Sleep timer") },
        text = {
            Column {
                if (ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack) {
                    Text(
                        if (ui.sleepEndOfTrack) "Stopping after this song." else "Music stops in ${fmtTime(ui.sleepRemainingMs)}.",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                listOf(5, 10, 15, 30, 45, 60).forEach { m ->
                    Text(
                        "$m minutes", style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { PlayerHub.sleepAfter(m); close() }
                            .padding(vertical = 12.dp),
                    )
                }
                Text(
                    "End of this song", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { PlayerHub.sleepAtEndOfTrack(); close() }
                        .padding(vertical = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { close() }) { Text("Close") } },
        dismissButton = {
            if (ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack) TextButton(onClick = { PlayerHub.cancelSleep(); close() }) { Text("Turn off") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistPicker(vm: MusicViewModel, songs: List<Song>) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val ids = remember(songs) { songs.map { it.id } }
    ModalBottomSheet(onDismissRequest = { vm.playlistTarget = null }) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                if (songs.size == 1) "Add “${songs[0].title}” to…" else "Add ${songs.size} songs to…",
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            ActionRow(Icons.Rounded.Add, "New playlist", { vm.playlistTarget = null; vm.newPlaylistFor = ids }, tint = MaterialTheme.colorScheme.primary)
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(playlists, key = { it.id }) { p ->
                    ActionRow(Icons.Rounded.QueueMusic, "${p.name}  ·  ${p.songIds.size}", {
                        vm.addToPlaylist(p.id, ids); vm.playlistTarget = null
                    })
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                label = { Text("Name") }, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NewPlaylistDialog(vm: MusicViewModel, songIds: List<Long>) {
    NameDialog("New playlist", "", "Create", onDismiss = { vm.newPlaylistFor = null }) { name ->
        val id = vm.createPlaylist(name, songIds)
        vm.newPlaylistFor = null
        if (songIds.isEmpty()) vm.go(Route.PlaylistPage(id))
    }
}

@Composable
private fun RenamePlaylistDialog(vm: MusicViewModel, id: Long) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val p = playlists.firstOrNull { it.id == id }
    if (p == null) { vm.renamePlaylistId = null; return }
    NameDialog("Rename playlist", p.name, "Save", onDismiss = { vm.renamePlaylistId = null }) { name ->
        vm.renamePlaylist(id, name); vm.renamePlaylistId = null
    }
}

@Composable
private fun DeletePlaylistDialog(vm: MusicViewModel, id: Long) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val p = playlists.firstOrNull { it.id == id }
    if (p == null) { vm.deletePlaylistId = null; return }
    AlertDialog(
        onDismissRequest = { vm.deletePlaylistId = null },
        icon = { Icon(Icons.Rounded.Delete, null) },
        title = { Text("Delete “${p.name}”?") },
        text = { Text("The songs stay on your device. Only the playlist is removed.") },
        confirmButton = {
            TextButton(onClick = {
                vm.deletePlaylistId = null
                vm.back()
                vm.deletePlaylist(id)
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { vm.deletePlaylistId = null }) { Text("Cancel") } },
    )
}

@Composable
private fun SongInfoDialog(song: Song, onDismiss: () -> Unit) {
    val rows = listOf(
        "Title" to song.title,
        "Artist" to song.artist,
        "Album" to song.album,
        "Year" to song.year.takeIf { it > 0 }?.toString(),
        "Track" to song.track.takeIf { it > 0 }?.toString(),
        "Length" to fmtTime(song.durationMs),
        "Size" to fmtSize(song.size),
        "Format" to song.mime,
        "File" to song.fileName,
        "Folder" to song.folder,
    ).filter { !it.second.isNullOrBlank() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Song info") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (k, v) ->
                    Column {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(v ?: "", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun LyricsEditor(vm: MusicViewModel, song: Song) {
    var text by remember(song.id) { mutableStateOf(vm.lyrics(song.id) ?: "") }
    var finding by remember(song.id) { mutableStateOf(false) }
    var note by remember(song.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val close = { vm.lyricsEditSong = null }
    if (finding) {
        LyricsSearchDialog(
            song,
            onPick = { picked -> text = picked; note = if (Lrc.isSynced(picked)) "Synced lyrics added." else "Lyrics added."; finding = false },
            onClose = { finding = false },
        )
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text("Lyrics · ${song.title}") },
        text = {
            Column {
                Text(
                    "Paste plain lyrics, or LRC lines like [01:23.45] to make them follow the song.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 320.dp),
                    placeholder = { Text("Lyrics") },
                )
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { finding = true }) { Text("Find online") }
                    note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp))
                    }
                }
                Text(
                    "Find online asks lrclib.net with the title and artist shown in the search box, which you can change. Nothing else is sent.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.saveLyrics(song.id, text.takeIf { it.isNotBlank() }); close() }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (vm.lyrics(song.id) != null) TextButton(onClick = { vm.saveLyrics(song.id, null); close() }) { Text("Remove") }
                TextButton(onClick = { close() }) { Text("Cancel") }
            }
        },
    )
}

/** Changes the song's name and its file name. Android asks once for permission to change the file. */
@Composable
private fun RenameSongDialog(vm: MusicViewModel, song: Song) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(song.title) }
    var pending by remember { mutableStateOf<String?>(null) }

    fun apply(name: String) {
        val ok = try {
            val ext = song.fileName.substringAfterLast('.', "")
            val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, name)
                put(MediaStore.MediaColumns.DISPLAY_NAME, if (ext.isEmpty()) safe else "$safe.$ext")
            }
            ctx.contentResolver.update(song.uri, values, null, null) > 0
        } catch (_: Throwable) {
            false
        }
        Toast.makeText(ctx, if (ok) "Renamed" else "Could not rename this song", Toast.LENGTH_SHORT).show()
        vm.renameSong = null
        if (ok) vm.refresh()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val name = pending
        if (r.resultCode == Activity.RESULT_OK && name != null) apply(name) else vm.renameSong = null
    }

    AlertDialog(
        onDismissRequest = { vm.renameSong = null },
        title = { Text("Rename") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    val name = text.trim()
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        pending = name
                        val pi = MediaStore.createWriteRequest(ctx.contentResolver, listOf(song.uri))
                        launcher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        apply(name)
                    }
                },
            ) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = { vm.renameSong = null }) { Text("Cancel") } },
    )
}
