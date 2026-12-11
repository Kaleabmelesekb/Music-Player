package dev.sonara.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.VideoActivity
import dev.sonara.player.player.PlayerHub

private data class TabSpec(val label: String, val on: ImageVector, val off: ImageVector)

private val tabs = listOf(
    TabSpec("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    TabSpec("Music", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    TabSpec("Videos", Icons.Rounded.Movie, Icons.Outlined.Movie),
    TabSpec("Mix", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
)

@Composable
fun AppRoot(vm: MusicViewModel, onRequestPermission: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()

    BackHandler(enabled = vm.nowPlayingOpen || vm.stack.isNotEmpty() || vm.tab != 0) {
        when {
            vm.nowPlayingOpen -> vm.nowPlayingOpen = false
            vm.stack.isNotEmpty() -> vm.back()
            else -> vm.tab = 0
        }
    }

    val view = LocalView.current
    val keepOn = settings.keepScreenOn && vm.nowPlayingOpen
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = { BottomArea(vm) },
        ) { pad ->
            val route = vm.stack.lastOrNull()
            Column(Modifier.padding(pad).fillMaxSize()) {
                when {
                    !vm.hasPermission && route == null && vm.tab != 2 && vm.tab != 3 -> PermissionScreen(onRequestPermission, Modifier.fillMaxSize())
                    route != null -> RouteScreen(vm, route, Modifier.fillMaxSize())
                    else -> {
                        TopBar(vm)
                        when (vm.tab) {
                            0 -> HomeScreen(vm, Modifier.fillMaxSize())
                            1 -> LibraryScreen(vm, Modifier.fillMaxSize())
                            2 -> VideosScreen(vm, Modifier.fillMaxSize())
                            else -> MixScreen(vm, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = vm.nowPlayingOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) { NowPlayingScreen(vm) }
        }
    }

    Sheets(vm)
}

/** The title of the section you are in, with search and settings always one tap away. */
@Composable
private fun TopBar(vm: MusicViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(vm.tab, Modifier.weight(1f), label = "title") { t ->
            if (t == 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(10.dp))
                    Text("Sonara", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Text(tabs[t].label, style = MaterialTheme.typography.headlineMedium)
            }
        }
        IconButton(onClick = { vm.go(dev.sonara.player.Route.Search) }) { Icon(Icons.Rounded.Search, "Search") }
        IconButton(onClick = { vm.go(dev.sonara.player.Route.Settings) }) { Icon(Icons.Rounded.Settings, "Settings") }
    }
}

/** A floating mini player above a floating, rounded dock. */
@Composable
private fun BottomArea(vm: MusicViewModel) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    Column(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 8.dp),
    ) {
        AnimatedVisibility(ui.hasTrack, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            Column {
                MiniPlayer(vm)
                Spacer(Modifier.height(8.dp))
            }
        }
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tabs.forEachIndexed { i, t ->
                    val selected = vm.tab == i
                    Row(
                        Modifier
                            .weight(if (selected) 1.5f else 1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { vm.selectTab(i) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (selected) t.on else t.off, t.label,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Text(t.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        EmptyState(
            Icons.Rounded.MusicNote, "Let Sonara find your music",
            "Sonara reads the audio files on your phone to build your library. Nothing is uploaded anywhere.",
        ) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRequest) { Text("Allow access") }
        }
    }
}

@Composable
private fun MiniPlayer(vm: MusicViewModel) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val position by rememberPlayerPosition(ui)
    val ctx = LocalContext.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        var swipe by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        Row(
            Modifier
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { swipe = 0f },
                        onHorizontalDrag = { _, d -> swipe += d },
                        onDragEnd = {
                            if (swipe < -90f) PlayerHub.next() else if (swipe > 90f) PlayerHub.previous()
                            swipe = 0f
                        },
                        onDragCancel = { swipe = 0f },
                    )
                }
                .clickable { if (ui.isVideo) VideoActivity.resume(ctx) else vm.nowPlayingOpen = true }
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Artwork(ui.currentId, ui.albumId, Modifier.size(46.dp), size = 128, seed = ui.album.ifBlank { ui.title })
                if (ui.isVideo) {
                    Icon(Icons.Rounded.Movie, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(ui.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (ui.isVideo) "Video" else ui.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { PlayerHub.toggle() }, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { if (ui.durationMs > 0) (position.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.size(40.dp), strokeWidth = 2.5.dp,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                )
                Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Play", Modifier.size(26.dp))
            }
            IconButton(onClick = { PlayerHub.next() }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(26.dp)) }
        }
    }
}
