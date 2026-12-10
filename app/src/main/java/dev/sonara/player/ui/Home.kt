package dev.sonara.player.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.SmartKind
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

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) {
                Text(greeting, style = MaterialTheme.typography.headlineLarge)
                Text(
                    "What are we playing?", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            val p = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(p, p.copy(alpha = 0.55f).compositeOver(Color(0xFF16101F)))))
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LibraryMusic, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Your library", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(
                        "${songs.size} songs", style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        "${albums.size} albums · ${fmtTotal(totalMs)}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.shuffle(songs, "All songs") },
                            enabled = songs.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onPrimary, contentColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle all")
                        }
                        FilledTonalButton(
                            onClick = { vm.play(vm.sorted(songs, dev.sonara.player.data.SongSort.Title), 0, "All songs") },
                            enabled = songs.isNotEmpty(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.2f),
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play")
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
            item { SectionHeader("Albums", action = "Library", onAction = { vm.selectTab(1) }) }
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
