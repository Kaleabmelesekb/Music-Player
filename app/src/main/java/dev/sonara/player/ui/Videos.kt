package dev.sonara.player.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.Video
import dev.sonara.player.data.VideoFolder
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.player.VideoThumbs

private fun videoPermission() =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

enum class VideoSort(val label: String) {
    Newest("Newest first"), Name("Name"), Longest("Longest"), Largest("Largest");

    fun apply(list: List<Video>): List<Video> = when (this) {
        Newest -> list.sortedByDescending { it.dateAdded }
        Name -> list.sortedBy { it.title.lowercase() }
        Longest -> list.sortedByDescending { it.durationMs }
        Largest -> list.sortedByDescending { it.size }
    }
}

/** Which videos are ticked while selecting, with what can be done to them. */
class VideoSelection {
    val ids = mutableStateListOf<Long>()
    val active: Boolean get() = ids.isNotEmpty()
    fun toggle(id: Long) { if (id in ids) ids.remove(id) else ids.add(id) }
    fun clear() = ids.clear()
}

class VideoActions(
    val share: (List<Video>) -> Unit,
    val delete: (List<Video>) -> Unit,
    val rename: (Video) -> Unit,
)

@Composable
private fun rememberVideoActions(vm: MusicViewModel, selection: VideoSelection): VideoActions {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<List<Video>?>(null) }
    var renaming by remember { mutableStateOf<Video?>(null) }
    var newName by remember { mutableStateOf<String?>(null) }

    fun applyRename(video: Video, name: String) {
        val ok = try {
            val old = ctx.contentResolver.query(video.uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }.orEmpty()
            val ext = old.substringAfterLast('.', "")
            val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val values = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, if (name.contains('.') || ext.isEmpty()) safe else "$safe.$ext")
            }
            ctx.contentResolver.update(video.uri, values, null, null) > 0
        } catch (_: Throwable) {
            false
        }
        Toast.makeText(ctx, if (ok) "Renamed" else "Could not rename this video", Toast.LENGTH_SHORT).show()
        renaming = null
        newName = null
        if (ok) { selection.clear(); vm.refreshVideos() }
    }
    val renameLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val v = renaming
        val n = newName
        if (r.resultCode == android.app.Activity.RESULT_OK && v != null && n != null) applyRename(v, n) else { renaming = null; newName = null }
    }
    renaming?.let { video ->
        if (newName == null) {
            RenameDialog(
                current = video.title,
                onDone = { name ->
                    if (Build.VERSION.SDK_INT >= 30) {
                        newName = name
                        val pi = MediaStore.createWriteRequest(ctx.contentResolver, listOf(video.uri))
                        renameLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        applyRename(video, name)
                    }
                },
                onClose = { renaming = null },
            )
        }
    }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection.clear()
        vm.refreshVideos()
    }
    pending?.let { list ->
        AlertDialog(
            onDismissRequest = { pending = null },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text(if (list.size == 1) "Delete this video?" else "Delete ${list.size} videos?") },
            text = { Text("The files are removed from your phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    if (Build.VERSION.SDK_INT >= 30) {
                        val pi = MediaStore.createDeleteRequest(ctx.contentResolver, list.map { it.uri })
                        deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        var failed = 0
                        list.forEach {
                            try { if (ctx.contentResolver.delete(it.uri, null, null) == 0) failed++ } catch (_: Throwable) { failed++ }
                        }
                        if (failed > 0) Toast.makeText(ctx, "Could not delete $failed of ${list.size}", Toast.LENGTH_SHORT).show()
                        selection.clear()
                        vm.refreshVideos()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
    return remember {
        VideoActions(
            share = { list ->
                val send = if (list.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, list[0].uri)
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list.map { it.uri }))
                send.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(send, "Share"))
            },
            delete = { list -> pending = list },
            rename = { v -> renaming = v },
        )
    }
}

@Composable
fun VideosScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val videos by vm.videos.collectAsStateWithLifecycle()
    val folders by vm.videoFolders.collectAsStateWithLifecycle()
    val positions by vm.videoPositions.collectAsStateWithLifecycle()
    val watched by vm.watched.collectAsStateWithLifecycle()
    var showFolders by rememberSaveable { mutableStateOf(true) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sortIx by rememberSaveable { mutableStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var streamDialog by remember { mutableStateOf(false) }
    val selection = remember { VideoSelection() }
    val actions = rememberVideoActions(vm, selection)
    val sort = VideoSort.entries[sortIx]

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        vm.hasVideoPermission = ok
        if (ok) vm.refreshVideos()
    }
    LaunchedEffect(Unit) {
        if (!vm.hasVideoPermission && ContextCompat.checkSelfPermission(ctx, videoPermission()) == PackageManager.PERMISSION_GRANTED) {
            vm.hasVideoPermission = true
        }
        if (vm.hasVideoPermission && videos.isEmpty()) vm.refreshVideos()
    }
    // Coming back from a video: the progress bars and watched ticks should be current.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshVideoProgress() }

    if (!vm.hasVideoPermission) {
        Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            EmptyState(Icons.Rounded.Movie, "Your videos, in one place", "Allow access to list the videos on your phone. Nothing leaves the device.") {
                Spacer(Modifier.height(8.dp))
                Button(onClick = { ask.launch(videoPermission()) }) { Text("Allow access") }
                TextButton(onClick = { streamDialog = true }) { Text("Or play a link") }
            }
        }
        if (streamDialog) StreamDialog(onDismiss = { streamDialog = false })
        return
    }

    val filtering = searching && query.isNotBlank()
    val flat = remember(videos, sortIx, query, searching) {
        val base = if (filtering) videos.filter { it.title.contains(query.trim(), true) } else videos
        sort.apply(base)
    }
    val continueList = remember(videos, positions, watched) {
        videos.filter { (positions[it.id] ?: 0L) > 5_000L && it.id !in watched }.sortedByDescending { it.dateAdded }.take(12)
    }

    Column(modifier.fillMaxSize()) {
        if (selection.active) {
            val chosen = videos.filter { it.id in selection.ids }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selection.clear() }) { Icon(Icons.Rounded.Close, "Cancel") }
                Text("${selection.ids.size} selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { selection.ids.clear(); selection.ids.addAll(flat.map { it.id }) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                if (chosen.size == 1) IconButton(onClick = { actions.rename(chosen[0]) }) { Icon(Icons.Rounded.Edit, "Rename") }
                IconButton(onClick = {
                    vm.setWatched(chosen.map { it.id }, !chosen.all { it.id in watched })
                    selection.clear()
                }) { Icon(Icons.Rounded.DoneAll, "Mark watched or unwatched") }
                IconButton(onClick = { selection.clear(); vm.withVault { vm.hideVideos(chosen) } }) { Icon(Icons.Rounded.VisibilityOff, "Hide in private vault") }
                IconButton(onClick = { actions.share(chosen) }) { Icon(Icons.Rounded.Share, "Share") }
                IconButton(onClick = { actions.delete(chosen) }) { Icon(Icons.Rounded.Delete, "Delete") }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = showFolders && !filtering, onClick = { showFolders = true; searching = false; query = "" }, label = { Text("Folders", maxLines = 1, softWrap = false) })
                    FilterChip(selected = !showFolders || filtering, onClick = { showFolders = false }, label = { Text("All videos", maxLines = 1, softWrap = false) })
                }
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(Icons.Rounded.Search, "Search videos") }
                IconButton(onClick = { vm.go(Route.Vault) }) { Icon(Icons.Rounded.Lock, "Private vault") }
                IconButton(onClick = { grid = !grid }) { Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, "Switch layout") }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Rounded.Sort, "Sort and more") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        VideoSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label, color = if (s == sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                                onClick = { sortIx = s.ordinal; sortMenu = false },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Network") },
                            leadingIcon = { Icon(Icons.Rounded.Dns, null) },
                            onClick = { sortMenu = false; vm.go(Route.Network) },
                        )
                        DropdownMenuItem(
                            text = { Text("Play a link") },
                            leadingIcon = { Icon(Icons.Rounded.Link, null) },
                            onClick = { sortMenu = false; streamDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Rescan") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                            onClick = { sortMenu = false; vm.refreshVideos() },
                        )
                    }
                }
            }
            if (searching) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search videos") },
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }

        val header: @Composable () -> Unit = {
            if (continueList.isNotEmpty() && !filtering) {
                SectionHeader("Continue watching")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(continueList, key = { "c-${it.id}" }) { v ->
                        Column(
                            Modifier
                                .width(200.dp)
                                .combinedClick { VideoActivity.start(ctx, continueList, continueList.indexOf(v)) },
                        ) {
                            VideoThumb(v, Modifier.fillMaxWidth().height(112.dp), positions[v.id] ?: 0L, false, RoundedCornerShape(8.dp))
                            Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
                            Text(
                                "${fmtTime(positions[v.id] ?: 0L)} of ${fmtTime(v.durationMs)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        when {
            videos.isEmpty() -> {
                if (vm.videosLoading) Text("Looking for videos…", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else EmptyState(Icons.Rounded.Movie, "No videos found", "Videos you record or download will show up here.")
            }
            showFolders && !filtering -> FolderList(
                folders, header, sort, positions, watched,
                onOpen = { f -> vm.go(Route.VideoFolderPage(f.path)) },
                onHide = { f -> vm.withVault { vm.hideVideoFolder(f.path) } },
            )
            else -> VideoCollection(
                videos = flat, grid = grid, positions = positions, watched = watched, selection = selection,
                header = header, empty = if (filtering) "No videos match “$query”." else null,
            )
        }
    }
    if (streamDialog) StreamDialog(onDismiss = { streamDialog = false })
}

/** The folder list, laid out like the Folders tab of the music side: a folder tile, the name, and what is inside. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderList(
    folders: List<VideoFolder>,
    header: @Composable () -> Unit,
    sort: VideoSort,
    positions: Map<Long, Long>,
    watched: Set<Long>,
    onOpen: (VideoFolder) -> Unit,
    onHide: (VideoFolder) -> Unit,
) {
    val ordered = remember(folders, sort) {
        when (sort) {
            VideoSort.Newest -> folders.sortedByDescending { f -> f.videos.maxOfOrNull { it.dateAdded } ?: 0L }
            VideoSort.Name -> folders.sortedBy { it.name.lowercase() }
            VideoSort.Longest -> folders.sortedByDescending { f -> f.videos.sumOf { it.durationMs } }
            VideoSort.Largest -> folders.sortedByDescending { f -> f.videos.sumOf { it.size } }
        }
    }
    val newSince = remember { System.currentTimeMillis() / 1000 - 3 * 24 * 3600 }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { header() }
        items(ordered, key = { "fo-${it.path}" }) { f ->
            var menu by remember { mutableStateOf(false) }
            val fresh = f.videos.count { it.dateAdded > newSince && it.id !in watched && (positions[it.id] ?: 0L) == 0L }
            Box {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onOpen(f) }, onLongClick = { menu = true })
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Folder, null, tint = Color(0xFFFFC53D), modifier = Modifier.size(32.dp)) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${f.videos.size} ${if (f.videos.size == 1) "video" else "videos"} · ${fmtSize(f.videos.sumOf { it.size })} · ${fmtTotal(f.videos.sumOf { it.durationMs })}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            f.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (fresh > 0) {
                        Text(
                            "$fresh NEW", color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Hide folder in private vault") }, onClick = { menu = false; onHide(f) })
                }
            }
        }
    }
}

/** A folder opened from the folder list. */
@Composable
fun VideoFolderScreen(vm: MusicViewModel, path: String, modifier: Modifier = Modifier) {
    val folders by vm.videoFolders.collectAsStateWithLifecycle()
    val positions by vm.videoPositions.collectAsStateWithLifecycle()
    val watched by vm.watched.collectAsStateWithLifecycle()
    val folder = folders.firstOrNull { it.path == path }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sortIx by rememberSaveable { mutableStateOf(1) }
    var sortMenu by remember { mutableStateOf(false) }
    val selection = remember { VideoSelection() }
    val actions = rememberVideoActions(vm, selection)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshVideoProgress() }

    Column(modifier.fillMaxSize()) {
        if (selection.active && folder != null) {
            val chosen = folder.videos.filter { it.id in selection.ids }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selection.clear() }) { Icon(Icons.Rounded.Close, "Cancel") }
                Text("${selection.ids.size} selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { selection.ids.clear(); selection.ids.addAll(folder.videos.map { it.id }) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                if (chosen.size == 1) IconButton(onClick = { actions.rename(chosen[0]) }) { Icon(Icons.Rounded.Edit, "Rename") }
                IconButton(onClick = {
                    vm.setWatched(chosen.map { it.id }, !chosen.all { it.id in watched })
                    selection.clear()
                }) { Icon(Icons.Rounded.DoneAll, "Mark watched or unwatched") }
                IconButton(onClick = { selection.clear(); vm.withVault { vm.hideVideos(chosen) } }) { Icon(Icons.Rounded.VisibilityOff, "Hide in private vault") }
                IconButton(onClick = { actions.share(chosen) }) { Icon(Icons.Rounded.Share, "Share") }
                IconButton(onClick = { actions.delete(chosen) }) { Icon(Icons.Rounded.Delete, "Delete") }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(folder?.name ?: "Folder", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (folder != null) Text("${folder.videos.size} videos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { grid = !grid }) { Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, "Switch layout") }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Rounded.Sort, "Sort") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        VideoSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label, color = if (s.ordinal == sortIx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                                onClick = { sortIx = s.ordinal; sortMenu = false },
                            )
                        }
                    }
                }
            }
        }
        if (folder == null) {
            Text("This folder is empty now.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val list = remember(folder, sortIx) { VideoSort.entries[sortIx].apply(folder.videos) }
            VideoCollection(list, grid, positions, watched, selection, header = {}, empty = null)
        }
    }
}

/** The videos themselves, as rows or as a grid, with tap to play and long-press to select. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoCollection(
    videos: List<Video>,
    grid: Boolean,
    positions: Map<Long, Long>,
    watched: Set<Long>,
    selection: VideoSelection,
    header: @Composable () -> Unit,
    empty: String?,
) {
    val ctx = LocalContext.current
    val newSince = remember { System.currentTimeMillis() / 1000 - 3 * 24 * 3600 }
    fun open(v: Video) {
        if (selection.active) selection.toggle(v.id) else VideoActivity.start(ctx, videos, videos.indexOf(v))
    }

    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp), modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.padding(horizontal = 0.dp)) { header() } }
            if (videos.isEmpty() && empty != null) item(span = { GridItemSpan(maxLineSpan) }) { Text(empty, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            gridItems(videos, key = { it.id }) { v ->
                val selected = v.id in selection.ids
                Column(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(onClick = { open(v) }, onLongClick = { selection.toggle(v.id) }),
                ) {
                    VideoThumb(
                        v, Modifier.fillMaxWidth().aspectRatio(16f / 9f), positions[v.id] ?: 0L, v.id in watched, RoundedCornerShape(8.dp),
                        selected = selected, isNew = v.dateAdded > newSince && v.id !in watched && (positions[v.id] ?: 0L) == 0L,
                    )
                    Text(
                        v.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (v.id in watched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                    Text(
                        listOf(v.resolution, fmtSize(v.size)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { header() }
            if (videos.isEmpty() && empty != null) item { Text(empty, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(videos, key = { it.id }) { v ->
                val selected = v.id in selection.ids
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .combinedClickable(onClick = { open(v) }, onLongClick = { selection.toggle(v.id) })
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VideoThumb(
                        v, Modifier.width(136.dp).height(77.dp), positions[v.id] ?: 0L, v.id in watched, RoundedCornerShape(6.dp),
                        selected = selected, isNew = v.dateAdded > newSince && v.id !in watched && (positions[v.id] ?: 0L) == 0L,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            v.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = if (v.id in watched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            listOf(v.resolution, fmtSize(v.size)).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val pos = positions[v.id] ?: 0L
                        if (pos > 5_000L && v.id !in watched) {
                            Text("Resume at ${fmtTime(pos)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

private fun resolutionTag(v: Video): String? {
    val long = maxOf(v.width, v.height)
    return when {
        long >= 3800 -> "4K"
        long >= 2500 -> "2K"
        long >= 1900 -> "1080p"
        long >= 1200 -> "720p"
        else -> null
    }
}

/** Preview picture with the length in a corner, a quality tag, a NEW mark, and a progress line for half-watched videos. */
@Composable
fun VideoThumb(
    v: Video,
    modifier: Modifier,
    position: Long,
    watched: Boolean,
    shape: RoundedCornerShape,
    selected: Boolean = false,
    isNew: Boolean = false,
) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(VideoThumbs.cached(v.id), v.id) {
        value = VideoThumbs.cached(v.id)
        if (value == null) value = VideoThumbs.load(ctx, v.id)
    }
    Box(modifier.clip(shape).background(Brush.linearGradient(placeholderColors(v.title).toList()))) {
        val b = bmp
        if (b != null) {
            val image = remember(b) { b.asImageBitmap() }
            Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).size(32.dp))
        }
        resolutionTag(v)?.let {
            Text(
                it, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (isNew) {
            Text(
                "NEW", color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Text(
            fmtTime(v.durationMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 5.dp, vertical = 1.dp),
        )
        if (watched) {
            Icon(Icons.Rounded.CheckCircle, "Watched", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(18.dp))
        }
        if (position > 5_000L && !watched && v.durationMs > 0) {
            LinearProgressIndicator(
                progress = { (position.toFloat() / v.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                trackColor = Color.Black.copy(alpha = 0.4f),
            )
        }
        if (selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/** Plays a link, with the last few remembered. */
@Composable
fun StreamDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }
    val recent = remember { PlayerHub.store.getString("recent_urls", "").split('\n').filter { it.isNotBlank() } }
    val valid = url.trim().let { it.startsWith("http://") || it.startsWith("https://") }
    fun go(u: String) {
        val clean = u.trim()
        val list = (listOf(clean) + recent.filter { it != clean }).take(6)
        PlayerHub.store.putString("recent_urls", list.joinToString("\n"))
        onDismiss()
        VideoActivity.startUrl(ctx, clean)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Play a link") },
        text = {
            Column {
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, singleLine = true,
                    label = { Text("https://…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Video files and HLS or DASH streams (.m3u8, .mpd).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (recent.isNotEmpty()) {
                    Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    recent.forEach { r ->
                        Text(
                            r, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().combinedClick { go(r) }.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { go(url) }, enabled = valid) { Text("Play") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tap-only shorthand so single-action rows read cleanly. */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClick(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)
