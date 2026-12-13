package dev.sonara.player.ui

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.data.Song
import dev.sonara.player.player.PlayerHub

@Composable
fun RouteScreen(vm: MusicViewModel, route: Route, modifier: Modifier = Modifier) {
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val stats by PlayerHub.stats.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val back = { vm.back(); Unit }

    when (route) {
        is Route.AlbumPage -> {
            val a = albums.firstOrNull { it.id == route.albumId && it.title == route.title }
            if (a == null) MissingPage(back, modifier) else DetailScreen(
                vm, a.title,
                listOf(a.artist, a.year.takeIf { it > 0 }?.toString(), "${a.songs.size} songs", fmtTotal(a.songs.sumOf { it.durationMs }))
                    .filterNotNull().joinToString(" · "),
                a.songs, a.title, a.songs.firstOrNull(), a.id, modifier, onBack = back,
            )
        }
        is Route.ArtistPage -> {
            val a = artists.firstOrNull { it.name == route.name }
            if (a == null) MissingPage(back, modifier) else DetailScreen(
                vm, a.name, "${a.albums.size} albums · ${a.songs.size} songs",
                a.songs, a.name, a.songs.firstOrNull(), a.songs.firstOrNull()?.albumId ?: -1L, modifier, onBack = back,
                extra = {
                    if (a.albums.isNotEmpty()) {
                        item { SectionHeader("Albums") }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(a.albums, key = { it.id to it.title }) { al ->
                                    AlbumCard(al, onClick = { vm.go(Route.AlbumPage(al.id, al.title)) })
                                }
                            }
                        }
                        item { SectionHeader("Songs") }
                    }
                },
            )
        }
        is Route.PlaylistPage -> {
            val p = playlists.firstOrNull { it.id == route.id }
            if (p == null) MissingPage(back, modifier) else {
                val list = remember(p, songs) { vm.playlistSongs(p) }
                DetailScreen(
                    vm, p.name, "${list.size} songs · ${fmtTotal(list.sumOf { it.durationMs })}",
                    list, p.name, list.firstOrNull(), list.firstOrNull()?.albumId ?: -1L, modifier,
                    playlistId = p.id, onBack = back,
                )
            }
        }
        is Route.FolderPage -> {
            val f = folders.firstOrNull { it.path == route.path }
            if (f == null) MissingPage(back, modifier) else DetailScreen(
                vm, f.name, f.path, f.songs, f.name, f.songs.firstOrNull(), f.songs.firstOrNull()?.albumId ?: -1L, modifier, onBack = back,
            )
        }
        is Route.GenrePage -> {
            val songsOfGenre = genres.firstOrNull { it.name == route.name }?.songs
            if (songsOfGenre == null) MissingPage(back, modifier) else DetailScreen(
                vm, route.name, "${songsOfGenre.size} songs · ${fmtTotal(songsOfGenre.sumOf { it.durationMs })}",
                songsOfGenre, route.name, songsOfGenre.firstOrNull(), songsOfGenre.firstOrNull()?.albumId ?: -1L, modifier, onBack = back,
            )
        }
        is Route.Smart -> {
            val list = remember(route.kind, songs, favs, stats) { vm.smartSongs(route.kind) }
            DetailScreen(
                vm, route.kind.title, "${list.size} songs", list, route.kind.title,
                list.firstOrNull(), list.firstOrNull()?.albumId ?: -1L, modifier, onBack = back,
            )
        }
        is Route.VideoFolderPage -> VideoFolderScreen(vm, route.path, modifier)
        Route.Vault -> VaultScreen(vm, modifier)
        Route.Equalizer -> EqualizerScreen(vm, modifier)
        Route.Network -> NetworkScreen(vm, modifier)
        Route.Search -> SearchScreen(vm, modifier)
        Route.Settings -> SettingsScreen(vm, modifier)
    }
}

@Composable
private fun MissingPage(onBack: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        IconButton(onClick = onBack, Modifier.padding(8.dp)) { Icon(Icons.Rounded.ArrowBack, "Back") }
        Text(
            "This is gone from your library.", style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
fun DetailScreen(
    vm: MusicViewModel,
    title: String,
    subtitle: String,
    songs: List<Song>,
    source: String,
    artSong: Song?,
    albumId: Long,
    modifier: Modifier = Modifier,
    playlistId: Long? = null,
    onBack: () -> Unit,
    extra: (LazyListScope.() -> Unit)? = null,
) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize(), state = vm.listState("detail:$source:$title:$albumId:$playlistId"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back") }
                    Spacer(Modifier.weight(1f))
                    if (playlistId != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Playlist options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; vm.renamePlaylistId = playlistId })
                                DropdownMenuItem(text = { Text("Delete playlist") }, onClick = { menu = false; vm.deletePlaylistId = playlistId })
                            }
                        }
                    }
                }
                Artwork(
                    artSong?.id ?: -1L, albumId,
                    Modifier
                        .size(220.dp)
                        .shadow(6.dp, RoundedCornerShape(6.dp)),
                    size = 640, shape = RoundedCornerShape(8.dp), seed = title,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp),
                )
                Text(
                    subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.play(songs, 0, source) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play")
                    }
                    FilledTonalButton(onClick = { vm.shuffle(songs, source) }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                    FilledTonalIconButton(onClick = { vm.playlistTarget = songs }, enabled = songs.isNotEmpty()) {
                        Icon(Icons.Rounded.PlaylistAdd, "Add all to a playlist")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        extra?.invoke(this)
        items(songs, key = { it.id }) { s ->
            SongRowV(vm, s, songs, source, ui, favs, playlistId)
        }
    }
}
