package dev.sonara.player.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.sonara.player.MusicViewModel
import dev.sonara.player.data.Song
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.player.PlayerUi

/**
 * A song line that knows about picking: a tap plays it, or ticks it while others are picked; a long press starts picking.
 * [list] is what the row belongs to, so "select all" and "play" use the same order the person sees.
 */
@Composable
fun SongRowV(
    vm: MusicViewModel,
    song: Song,
    list: List<Song>,
    source: String,
    ui: PlayerUi,
    favs: Set<Long>,
    playlistId: Long? = null,
    modifier: Modifier = Modifier,
) {
    val selecting = vm.selecting
    SongRow(
        song, current = song.id == ui.currentId, playing = ui.isPlaying, favorite = song.id in favs,
        onClick = { if (vm.selecting) vm.toggleSelect(song.id) else vm.play(list, list.indexOf(song), source) },
        onMore = {
            vm.actionPlaylist = playlistId
            vm.actionSong = song
        },
        modifier = modifier,
        selecting = selecting,
        selected = selecting && song.id in vm.selected,
        hasLyrics = vm.lyrics(song.id) != null,
        onLongClick = { if (vm.selecting) vm.toggleSelect(song.id) else vm.beginSelect(song, list, playlistId) },
    )
}

/** Sits on top of the page while songs are picked: how many, and what to do with them. */
@Composable
fun SelectionBar(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var more by remember { mutableStateOf(false) }
    val n = vm.selected.size
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Rounded.Close, "Cancel") }
        Text("$n picked", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Rounded.SelectAll, "Select all") }
        IconButton(onClick = {
            val songs = vm.selectedSongs()
            vm.clearSelection()
            if (songs.isNotEmpty()) vm.play(songs, 0, "Picked songs")
        }) { Icon(Icons.Rounded.PlayArrow, "Play") }
        IconButton(onClick = {
            val songs = vm.selectedSongs()
            vm.clearSelection()
            if (songs.isNotEmpty()) vm.playlistTarget = songs
        }) { Icon(Icons.Rounded.PlaylistAdd, "Add to playlist") }
        IconButton(onClick = {
            val songs = vm.selectedSongs()
            if (songs.isNotEmpty()) vm.deleteSongs = songs
        }) { Icon(Icons.Rounded.Delete, "Delete") }
        Box {
            IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "More") }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                DropdownMenuItem(text = { Text("Play next") }, onClick = {
                    more = false
                    val songs = vm.selectedSongs()
                    vm.clearSelection()
                    songs.asReversed().forEach { PlayerHub.playNext(it) }
                    Toast.makeText(ctx, "${songs.size} songs play next", Toast.LENGTH_SHORT).show()
                })
                DropdownMenuItem(text = { Text("Add to queue") }, onClick = {
                    more = false
                    val songs = vm.selectedSongs()
                    vm.clearSelection()
                    PlayerHub.addToQueue(songs)
                    Toast.makeText(ctx, "${songs.size} songs added to the queue", Toast.LENGTH_SHORT).show()
                })
                DropdownMenuItem(text = { Text("Hide in private vault") }, onClick = {
                    more = false
                    val songs = vm.selectedSongs()
                    vm.clearSelection()
                    vm.withVault { vm.hideSongs(songs) }
                })
                DropdownMenuItem(text = { Text("Add to favorites") }, onClick = {
                    more = false
                    val songs = vm.selectedSongs()
                    vm.clearSelection()
                    val favs = vm.favorites.value
                    songs.filter { it.id !in favs }.forEach { vm.toggleFavorite(it.id) }
                })
                vm.selectPlaylist?.let { pid ->
                    DropdownMenuItem(text = { Text("Remove from this playlist") }, onClick = {
                        more = false
                        val songs = vm.selectedSongs()
                        vm.clearSelection()
                        songs.forEach { vm.removeFromPlaylist(pid, it.id) }
                    })
                }
            }
        }
    }
}
