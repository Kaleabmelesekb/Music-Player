package dev.sonara.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.player.PlayerHub

private data class TabSpec(val label: String, val on: ImageVector, val off: ImageVector)

private val tabs = listOf(
    TabSpec("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    TabSpec("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    TabSpec("Videos", Icons.Rounded.Movie, Icons.Outlined.Movie),
    TabSpec("Search", Icons.Rounded.Search, Icons.Outlined.Search),
    TabSpec("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

@Composable
fun AppRoot(vm: MusicViewModel, onRequestPermission: () -> Unit) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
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
            bottomBar = {
                Column {
                    if (ui.hasTrack) MiniPlayer(vm)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEachIndexed { i, t ->
                            val selected = vm.tab == i && vm.stack.isEmpty()
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(i) },
                                icon = { Icon(if (selected) t.on else t.off, t.label) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            val body = Modifier.padding(pad)
            val route = vm.stack.lastOrNull()
            when {
                !vm.hasPermission -> PermissionScreen(onRequestPermission, body)
                route != null -> RouteScreen(vm, route, body)
                else -> when (vm.tab) {
                    0 -> HomeScreen(vm, body)
                    1 -> LibraryScreen(vm, body)
                    2 -> VideosScreen(vm, body)
                    3 -> SearchScreen(vm, body)
                    else -> SettingsScreen(vm, body)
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
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.nowPlayingOpen = true }
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(ui.currentId, ui.albumId, Modifier.size(46.dp), size = 128, seed = ui.album)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(ui.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        ui.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { PlayerHub.toggle() }) {
                    Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Play", Modifier.size(30.dp))
                }
                IconButton(onClick = { PlayerHub.next() }) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(28.dp)) }
            }
            LinearProgressIndicator(
                progress = { if (ui.durationMs > 0) (position.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
        }
    }
}
