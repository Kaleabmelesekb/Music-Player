package dev.sonara.player.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.Video
import dev.sonara.player.player.VideoThumbs

private fun videoPermission() =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun VideosScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val videos by vm.videos.collectAsStateWithLifecycle()
    val folders by vm.videoFolders.collectAsStateWithLifecycle()
    val positions by vm.videoPositions.collectAsStateWithLifecycle()
    val watched by vm.watched.collectAsStateWithLifecycle()
    var byFolder by rememberSaveable { mutableStateOf(true) }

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
            }
        }
        return
    }

    val all = videos
    val continueList = remember(all, positions, watched) {
        all.filter { (positions[it.id] ?: 0L) > 5_000L && it.id !in watched }
            .sortedByDescending { it.dateAdded }.take(12)
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Videos", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.refreshVideos() }) { Icon(Icons.Rounded.Refresh, "Rescan videos") }
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = byFolder, onClick = { byFolder = true }, label = { Text("Folders") })
                FilterChip(selected = !byFolder, onClick = { byFolder = false }, label = { Text("All, newest first") })
            }
        }

        if (all.isEmpty()) {
            item {
                if (vm.videosLoading) {
                    Text("Looking for videos…", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    EmptyState(Icons.Rounded.Movie, "No videos found", "Videos you record or download will show up here.")
                }
            }
        } else {
            if (continueList.isNotEmpty()) {
                item { SectionHeader("Continue watching") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(continueList, key = { "c-${it.id}" }) { v ->
                            Column(
                                Modifier
                                    .width(200.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { VideoActivity.start(ctx, continueList, continueList.indexOf(v)) },
                            ) {
                                VideoThumb(v, Modifier.fillMaxWidth().height(112.dp), positions[v.id] ?: 0L, v.id in watched, RoundedCornerShape(14.dp))
                                Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                Text(
                                    "${fmtTime(positions[v.id] ?: 0L)} of ${fmtTime(v.durationMs)}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (byFolder) {
                folders.forEach { f ->
                    item(key = "h-${f.path}") {
                        SectionHeader(f.name)
                    }
                    items(f.videos, key = { "f-${it.id}" }) { v ->
                        VideoRow(v, positions[v.id] ?: 0L, v.id in watched) { VideoActivity.start(ctx, f.videos, f.videos.indexOf(v)) }
                    }
                }
            } else {
                item { SectionHeader("All videos") }
                items(all, key = { "a-${it.id}" }) { v ->
                    VideoRow(v, positions[v.id] ?: 0L, v.id in watched) { VideoActivity.start(ctx, all, all.indexOf(v)) }
                }
            }
        }
    }
}

@Composable
private fun VideoRow(v: Video, position: Long, watched: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoThumb(v, Modifier.width(132.dp).height(74.dp), position, watched, RoundedCornerShape(12.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                v.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (watched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                listOf(v.resolution, fmtSize(v.size)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (watched) Icon(Icons.Rounded.CheckCircle, "Watched", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

/** Preview picture with the length in a corner and a progress line along the bottom for half-watched videos. */
@Composable
private fun VideoThumb(v: Video, modifier: Modifier, position: Long, watched: Boolean, shape: RoundedCornerShape) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(VideoThumbs.cached(v.id), v.id) {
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
        Text(
            fmtTime(v.durationMs),
            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.7f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
        if (position > 5_000L && !watched && v.durationMs > 0) {
            LinearProgressIndicator(
                progress = { (position.toFloat() / v.durationMs).coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                trackColor = Color.Black.copy(alpha = 0.4f),
            )
        }
    }
}
