package dev.sonara.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.sonara.player.MusicViewModel
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.Song
import dev.sonara.player.data.Video

/** Asks for a new PIN twice. [onDone] gets it once both match and it is 4 to 8 digits. */
@Composable
fun PinCreateDialog(title: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val problem = when {
        pin.length < 4 -> "Use 4 to 8 digits."
        again.isNotEmpty() && again != pin -> "The two PINs are different."
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This PIN opens the private vault. If you forget it, the only way back in is a reset, which shows everything that was hidden again.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8) }, label = { Text("PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    again, { again = it.filter { c -> c.isDigit() }.take(8) }, label = { Text("Repeat the PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (problem != null && (pin.isNotEmpty() || again.isNotEmpty())) {
                    Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(enabled = problem == null && again == pin, onClick = { onDone(pin) }) { Text("Save PIN") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PinEnterDialog(check: (String) -> Boolean, onOk: () -> Unit, onForgot: () -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, null) },
        title = { Text("Enter your PIN") },
        text = {
            Column {
                OutlinedTextField(
                    pin, { pin = it.filter { c -> c.isDigit() }.take(8); wrong = false }, label = { Text("PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), isError = wrong,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (wrong) Text("That is not the PIN.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onForgot) { Text("Forgot the PIN?") }
            }
        },
        confirmButton = {
            TextButton(enabled = pin.length >= 4, onClick = { if (check(pin)) onOk() else { wrong = true; pin = "" } }) { Text("Open") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private sealed interface Inside {
    data class SongFolder(val path: String) : Inside
    data class VideoFolder(val path: String) : Inside
}

/** Hidden songs, videos and folders. Locked behind the PIN, and locked again when the app is left. */
@Composable
fun VaultScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var hasPin by remember { mutableStateOf(vm.vault.hasPin()) }
    var unlocked by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(true) }
    var making by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var inside by remember { mutableStateOf<Inside?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { unlocked = false; inside = null; asking = true }

    val version = vm.vaultVersion
    val songs = remember(version) { vm.vaultSongs() }
    val videos = remember(version) { vm.vaultVideos() }
    val songFolders = remember(version) { vm.vaultSongFolders() }
    val videoFolders = remember(version) { vm.vaultVideoFolders() }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (inside != null) inside = null else vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Text("Private vault", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (unlocked) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Change PIN") }, onClick = { menu = false; changing = true })
                        DropdownMenuItem(text = { Text("Lock now") }, onClick = { menu = false; unlocked = false; inside = null; asking = true })
                    }
                }
            }
        }

        when {
            !hasPin -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                EmptyState(
                    Icons.Rounded.Lock, "Keep things private",
                    "Make a PIN, then hide songs and videos. They vanish from every list and wait here, behind the PIN.",
                ) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { making = true }) { Text("Make a PIN") }
                }
            }
            !unlocked -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                EmptyState(Icons.Rounded.Lock, "Locked", "Enter your PIN to see what is hidden.") {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { asking = true }) { Text("Enter PIN") }
                }
            }
            else -> VaultContent(vm, inside, songs, videos, songFolders, videoFolders, onOpen = { inside = it }, ctx = ctx)
        }
    }

    if (making) {
        PinCreateDialog("Make a PIN", onDone = { vm.vault.setPin(it); hasPin = true; unlocked = true; making = false }, onDismiss = { making = false })
    }
    if (changing) {
        PinCreateDialog("New PIN", onDone = { vm.vault.setPin(it); changing = false }, onDismiss = { changing = false })
    }
    if (hasPin && !unlocked && asking && !forgot) {
        PinEnterDialog(
            check = { vm.vault.check(it) },
            onOk = { unlocked = true; asking = false },
            onForgot = { forgot = true },
            onDismiss = { asking = false },
        )
    }
    if (forgot) {
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text("Reset the vault?") },
            text = { Text("The PIN is removed and everything that was hidden shows in your lists again. Nothing is deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetVault()
                    hasPin = false
                    unlocked = false
                    forgot = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { forgot = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun VaultContent(
    vm: MusicViewModel,
    inside: Inside?,
    songs: List<Song>,
    videos: List<Video>,
    songFolders: List<dev.sonara.player.data.Folder>,
    videoFolders: List<dev.sonara.player.data.VideoFolder>,
    onOpen: (Inside) -> Unit,
    ctx: android.content.Context,
) {
    val colors = MaterialTheme.colorScheme
    when (inside) {
        is Inside.SongFolder -> {
            val f = songFolders.firstOrNull { it.path == inside.path }
            val list = f?.songs.orEmpty()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    FolderHead(f?.name ?: "Folder", "${list.size} songs", onUnhide = { vm.unhideSongFolder(inside.path) })
                }
                items(list, key = { "fs-${it.id}" }) { s -> SongLine(s, null) { vm.play(list, list.indexOf(s), "Private vault") } }
            }
        }
        is Inside.VideoFolder -> {
            val f = videoFolders.firstOrNull { it.path == inside.path }
            val list = f?.videos.orEmpty()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    FolderHead(f?.name ?: "Folder", "${list.size} videos", onUnhide = { vm.unhideVideoFolder(inside.path) })
                }
                items(list, key = { "fv-${it.id}" }) { v -> VideoLine(v, null) { VideoActivity.start(ctx, list, list.indexOf(v)) } }
            }
        }
        null -> {
            val empty = songs.isEmpty() && videos.isEmpty() && songFolders.isEmpty() && videoFolders.isEmpty()
            if (empty) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    EmptyState(
                        Icons.Rounded.Lock, "Nothing hidden yet",
                        "Open a song's menu and choose Hide, or pick videos and songs and tap the hide button. Folders hide with a long press.",
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (songFolders.isNotEmpty() || videoFolders.isNotEmpty()) item { SectionHeader("Folders") }
                    items(songFolders, key = { "sf-${it.path}" }) { f ->
                        FolderLine(f.name, "${f.songs.size} songs", f.path, { onOpen(Inside.SongFolder(f.path)) }) { vm.unhideSongFolder(f.path) }
                    }
                    items(videoFolders, key = { "vf-${it.path}" }) { f ->
                        FolderLine(f.name, "${f.videos.size} videos", f.path, { onOpen(Inside.VideoFolder(f.path)) }) { vm.unhideVideoFolder(f.path) }
                    }
                    if (songs.isNotEmpty()) item { SectionHeader("Songs") }
                    items(songs, key = { "s-${it.id}" }) { s ->
                        SongLine(s, { vm.unhideSongs(listOf(s.id)) }) { vm.play(songs, songs.indexOf(s), "Private vault") }
                    }
                    if (videos.isNotEmpty()) item { SectionHeader("Videos") }
                    items(videos, key = { "v-${it.id}" }) { v ->
                        VideoLine(v, { vm.unhideVideos(listOf(v.id)) }) { VideoActivity.start(ctx, videos, videos.indexOf(v)) }
                    }
                    item {
                        Text(
                            "Hidden here means hidden inside Sonara. The files stay where they are, so a file manager or gallery can still show them.",
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderHead(name: String, count: String, onUnhide: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onUnhide) { Text("Unhide folder") }
    }
}

@Composable
private fun FolderLine(name: String, count: String, path: String, onClick: () -> Unit, onUnhide: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Folder, null, tint = Color(0xFFFFC53D)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count · $path", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onUnhide) { Text("Unhide") }
    }
}

@Composable
private fun SongLine(song: Song, onUnhide: (() -> Unit)?, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.id, song.albumId, Modifier.size(52.dp), size = 160, seed = song.album)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onUnhide != null) TextButton(onClick = onUnhide) { Text("Unhide") }
    }
}

@Composable
private fun VideoLine(video: Video, onUnhide: (() -> Unit)?, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoThumb(video, Modifier.width(100.dp).height(56.dp), 0L, false, RoundedCornerShape(6.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(fmtSize(video.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onUnhide != null) TextButton(onClick = onUnhide) { Text("Unhide") }
    }
}
