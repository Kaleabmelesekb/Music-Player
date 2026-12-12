package dev.sonara.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.HourglassBottom as Hourglass
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.SmartKind
import dev.sonara.player.player.PlayerHub

/** One tap into the songs you are most likely to want: everything shuffled, and the smart lists. */
@Composable
fun MixScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val stats by PlayerHub.stats.collectAsStateWithLifecycle()
    val favCount = remember(favs, songs) { vm.smartSongs(SmartKind.Favorites).size }
    val addedCount = remember(songs) { vm.smartSongs(SmartKind.RecentlyAdded).size }
    val playedCount = remember(stats.counts, songs) { vm.smartSongs(SmartKind.MostPlayed).size }
    val recentCount = remember(stats.recents, songs) { vm.smartSongs(SmartKind.RecentlyPlayed).size }

    val neverPlayed = remember(songs, stats.counts) { songs.filter { (stats.counts[it.id] ?: 0) == 0 } }
    val quick = remember(songs) { songs.filter { it.durationMs in 1..179_999 } }
    val long = remember(songs) { songs.filter { it.durationMs >= 360_000 } }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MixTile("Shuffle all", "${songs.size} songs", Icons.Rounded.Shuffle, true, Modifier.fillMaxWidth()) { vm.shuffle(songs, "All songs") }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MixTile("Favorites", "$favCount songs", Icons.Rounded.Favorite, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.Favorites)) }
            MixTile("Recently added", "$addedCount songs", Icons.Rounded.NewReleases, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.RecentlyAdded)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MixTile("Most played", "$playedCount songs", Icons.Rounded.TrendingUp, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.MostPlayed)) }
            MixTile("Recently played", "$recentCount songs", Icons.Rounded.History, false, Modifier.weight(1f)) { vm.go(Route.Smart(SmartKind.RecentlyPlayed)) }
        }
        Text("Made for you", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MixTile("Surprise me", "30 random songs", Icons.Rounded.Casino, false, Modifier.weight(1f)) {
                if (songs.isNotEmpty()) vm.play(songs.shuffled().take(30), 0, "Surprise me")
            }
            MixTile("Never played", "${neverPlayed.size} songs", Icons.Rounded.FiberNew, false, Modifier.weight(1f)) {
                if (neverPlayed.isNotEmpty()) vm.play(neverPlayed.shuffled(), 0, "Never played")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MixTile("Quick hits", "${quick.size} under 3 min", Icons.Rounded.Bolt, false, Modifier.weight(1f)) {
                if (quick.isNotEmpty()) vm.play(quick.shuffled(), 0, "Quick hits")
            }
            MixTile("Long listens", "${long.size} over 6 min", Icons.Rounded.Hourglass, false, Modifier.weight(1f)) {
                if (long.isNotEmpty()) vm.play(long.shuffled(), 0, "Long listens")
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MixTile(title: String, sub: String, icon: ImageVector, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .heightIn(min = 124.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, null, tint = if (primary) fg else MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = fg)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (primary) fg.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
