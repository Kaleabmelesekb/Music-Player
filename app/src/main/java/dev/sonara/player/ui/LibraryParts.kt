package dev.sonara.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sonara.player.data.Artist

/** The count on the left, and on the right how the list is sorted, with the page's menu next to it. */
@Composable
fun PageHeader(count: String, sortLabel: String?, reversed: Boolean, onSort: () -> Unit, menu: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            count, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (sortLabel != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSort)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sortLabel, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null,
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        menu()
    }
}

/** "Sort order": tap a choice to use it, tap the chosen one again to flip its direction. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortSheet(
    options: List<String>,
    selected: Int,
    reversed: Boolean,
    skipFillers: BoolPref?,
    onPick: (index: Int, reversed: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            Text("Sort order", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            HorizontalDivider()
            if (skipFillers != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { skipFillers.v = !skipFillers.v }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (skipFillers.v) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null,
                        tint = if (skipFillers.v) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(24.dp))
                    Text("Skip Fillers", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "  (A, An, The, Symbols..)", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            options.forEachIndexed { i, label ->
                val on = i == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onPick(i, if (on) !reversed else false) }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(24.dp)) {
                        if (on) Icon(if (reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(24.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** How a grid page is laid out: how many columns, round or square pictures, and optionally a plain list. */
class GridPrefs(val cols: IntPref, val round: BoolPref, val list: BoolPref? = null)

/** The three dots of a Music page: shuffle, sort, grid size and style, and so on. */
@Composable
fun LibMenu(
    onShuffle: () -> Unit,
    onSort: (() -> Unit)?,
    grid: GridPrefs?,
    albumArtists: BoolPref?,
    onAlbumArtistsChanged: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var sub by remember { mutableIntStateOf(0) }
    Box {
        IconButton(onClick = { sub = 0; open = true }) { Icon(Icons.Rounded.MoreVert, "Options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            when (sub) {
                1 -> if (grid != null) {
                    MenuTitle("Grid size")
                    (1..4).forEach { n ->
                        DropdownMenuItem(
                            text = { Text("$n") },
                            trailingIcon = { RadioButton(selected = grid.cols.v == n, onClick = null) },
                            onClick = { grid.cols.v = n; open = false },
                        )
                    }
                }
                2 -> if (grid != null) {
                    MenuTitle("Grid style")
                    listOf("Default" to false, "Circular" to true).forEach { (label, round) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            trailingIcon = { RadioButton(selected = grid.round.v == round, onClick = null) },
                            onClick = { grid.round.v = round; open = false },
                        )
                    }
                }
                else -> {
                    DropdownMenuItem(text = { Text("Shuffle All") }, onClick = { open = false; onShuffle() })
                    if (onSort != null) DropdownMenuItem(text = { Text("Sort order") }, onClick = { open = false; onSort() })
                    if (grid != null && grid.list?.v != true) {
                        DropdownMenuItem(text = { Text("Grid size") }, trailingIcon = { Text("›") }, onClick = { sub = 1 })
                        DropdownMenuItem(text = { Text("Grid style") }, trailingIcon = { Text("›") }, onClick = { sub = 2 })
                    }
                    grid?.list?.let { list ->
                        DropdownMenuItem(
                            text = { Text("List view") },
                            trailingIcon = { Checkbox(checked = list.v, onCheckedChange = null) },
                            onClick = { list.v = !list.v; open = false },
                        )
                    }
                    if (albumArtists != null) {
                        DropdownMenuItem(
                            text = { Text("Album artists") },
                            trailingIcon = { Checkbox(checked = albumArtists.v, onCheckedChange = null) },
                            onClick = { albumArtists.v = !albumArtists.v; open = false; onAlbumArtistsChanged() },
                        )
                    }
                    DropdownMenuItem(text = { Text("Settings") }, onClick = { open = false; onSettings() })
                }
            }
        }
    }
}

@Composable
private fun MenuTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** One cell of the album and artist grids: a square (or round) picture with two lines under it. */
@Composable
fun LibTile(
    title: String,
    subtitle: String,
    round: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable (Modifier, Shape) -> Unit,
) {
    val shape: Shape = if (round) CircleShape else RoundedCornerShape(8.dp)
    val align = if (round) TextAlign.Center else TextAlign.Start
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        art(Modifier.fillMaxWidth().aspectRatio(1f), shape)
        Spacer(Modifier.height(6.dp))
        Text(
            title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = align, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** An artist's picture: one cover, or a collage of their albums (two side by side, four in a square). */
@Composable
fun ArtistArt(artist: Artist, modifier: Modifier, shape: Shape, size: Int = 300) {
    val covers = remember(artist) { artist.songs.distinctBy { it.albumId }.take(4) }
    Box(modifier.clip(shape)) {
        when {
            covers.size >= 4 -> Column(Modifier.fillMaxSize()) {
                covers.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        pair.forEach { Artwork(it.id, it.albumId, Modifier.weight(1f).fillMaxHeight(), 200, RoundedCornerShape(0.dp), artist.name) }
                    }
                }
            }
            covers.size >= 2 -> Row(Modifier.fillMaxSize()) {
                covers.take(2).forEach { Artwork(it.id, it.albumId, Modifier.weight(1f).fillMaxHeight(), 300, RoundedCornerShape(0.dp), artist.name) }
            }
            else -> {
                val c = covers.firstOrNull()
                Artwork(c?.id ?: -1L, c?.albumId ?: -1L, Modifier.fillMaxSize(), size, RoundedCornerShape(0.dp), artist.name)
            }
        }
    }
}

/** The round button at the bottom corner that shuffles everything. */
@Composable
fun ShuffleFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(58.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Shuffle, "Shuffle all", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(26.dp)) }
}

/** The grid size the person picked is for a phone; a wider screen fits proportionally more tiles in the same size. */
@androidx.compose.runtime.Composable
fun wideCols(base: Int): Int {
    val w = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    return if (w < 600) base else (base * minOf(w, 1100) / 400f).toInt().coerceIn(base, 10)
}
