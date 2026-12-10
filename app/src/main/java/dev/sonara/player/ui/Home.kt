package dev.sonara.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.SmartKind
import dev.sonara.player.VideoActivity
import dev.sonara.player.player.PlayerHub
import java.util.Calendar

@Composable
fun HomeScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val stats by PlayerHub.stats.collectAsStateWithLifecycle()
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            in 18..22 -> "Good evening"
            else -> "Late night listening"
        }
    }
    val recent = remember(stats.recents, songs) { vm.smartSongs(SmartKind.RecentlyPlayed).take(15) }
    val mostPlayed = remember(stats.counts, songs) { vm.smartSongs(SmartKind.MostPlayed).take(15) }
    val added = remember(songs) { vm.smartSongs(SmartKind.RecentlyAdded).take(15) }
    val favorites = remember(favs, songs) { vm.smartSongs(SmartKind.Favorites).take(15) }
    val totalMs = remember(songs) { songs.sumOf { it.durationMs } }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val videos by vm.videos.collectAsStateWithLifecycle()
    val positions by vm.videoPositions.collectAsStateWithLifecycle()
    val watched by vm.watched.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { vm.refreshVideoProgress() }
    val continueVideos = remember(videos, positions, watched) {
        videos.filter { (positions[it.id] ?: 0L) > 5_000L && it.id !in watched }.take(10)
    }

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)) {
                Text(greeting, style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (songs.isEmpty()) "Let's find your music" else "${songs.size} songs · ${albums.size} albums · ${fmtTotal(totalMs)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            // Looks like a search box, opens the search page.
            Row(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { vm.go(Route.Search) }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text("Search songs, albums, videos", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Shuffle all", Icons.Rounded.Shuffle, true, Modifier.weight(1f)) { vm.shuffle(songs, "All songs") }
                    QuickTile("Favorites", Icons.Rounded.Favorite, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.Favorites)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Recently added", Icons.Rounded.NewReleases, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.RecentlyAdded)) }
                    QuickTile("Most played", Icons.Rounded.TrendingUp, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.MostPlayed)) }
                }
            }
        }
        if (continueVideos.isNotEmpty()) {
            item { SectionHeader("Continue watching", action = "Videos", onAction = { vm.selectTab(2) }) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(continueVideos, key = { "cv-${it.id}" }) { v ->
                        Column(
                            Modifier
                                .width(190.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { VideoActivity.start(ctx, continueVideos, continueVideos.indexOf(v)) },
                        ) {
                            VideoThumb(v, Modifier.fillMaxWidth().height(107.dp), positions[v.id] ?: 0L, false, RoundedCornerShape(16.dp))
                            Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
                            Text(
                                "${fmtTime((positions[v.id] ?: 0L))} of ${fmtTime(v.durationMs)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionHeader("Jump back in", action = "All", onAction = { vm.go(Route.Smart(SmartKind.RecentlyPlayed)) }) }
            item { SongRowOf(recent, vm, "Recently played", ui.currentId) }
        }
        if (mostPlayed.isNotEmpty()) {
            item { SectionHeader("On repeat", action = "All", onAction = { vm.go(Route.Smart(SmartKind.MostPlayed)) }) }
            item { SongRowOf(mostPlayed, vm, "Most played", ui.currentId) }
        }
        if (favorites.isNotEmpty()) {
            item { SectionHeader("Favorites", action = "All", onAction = { vm.go(Route.Smart(SmartKind.Favorites)) }) }
            item { SongRowOf(favorites, vm, "Favorites", ui.currentId) }
        }
        if (added.isNotEmpty()) {
            item { SectionHeader("Fresh in your library", action = "All", onAction = { vm.go(Route.Smart(SmartKind.RecentlyAdded)) }) }
            item { SongRowOf(added, vm, "Recently added", ui.currentId) }
        }
        if (albums.isNotEmpty()) {
            item { SectionHeader("Albums", action = "Music", onAction = { vm.selectTab(1) }) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(albums.take(20), key = { it.id to it.title }) { a ->
                        AlbumCard(a, onClick = { vm.go(Route.AlbumPage(a.id, a.title)) })
                    }
                }
            }
        }
        if (songs.isEmpty()) {
            item {
                EmptyState(
                    Icons.Rounded.LibraryMusic, "No music found",
                    "Put some songs on your phone, then open Settings and rescan the library.",
                    Modifier.padding(top = 24.dp),
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun QuickTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (primary) fg else MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SongRowOf(list: List<dev.sonara.player.data.Song>, vm: MusicViewModel, from: String, currentId: Long) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list, key = { it.id }) { s ->
            SongCard(s, onClick = { vm.play(list, list.indexOf(s), from) })
        }
    }
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha
    return Color(
        red = red * a + background.red * (1 - a),
        green = green * a + background.green * (1 - a),
        blue = blue * a + background.blue * (1 - a),
        alpha = 1f,
    )
}
