@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.sonara.player.ui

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ViewList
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import dev.sonara.player.SmartKind
import dev.sonara.player.data.SongSort
import dev.sonara.player.player.PlayerHub
import kotlinx.coroutines.launch

private val TabNames = listOf("Songs", "Albums", "Artists", "Playlists", "Folders")

@Composable
fun LibraryScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(initialPage = vm.libraryPage, pageCount = { TabNames.size })
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { vm.libraryPage = it } }
    val scope = rememberCoroutineScope()
    Column(modifier) {
        Spacer(Modifier.height(4.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(TabNames.size) { i ->
                val sel = pager.currentPage == i
                Text(
                    TabNames[i],
                    style = MaterialTheme.typography.labelLarge,
                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
            when (page) {
                0 -> SongsPage(vm)
                1 -> AlbumsPage(vm)
                2 -> ArtistsPage(vm)
                3 -> PlaylistsPage(vm)
                else -> FoldersPage(vm)
            }
        }
    }
}

@Composable
private fun SongsPage(vm: MusicViewModel) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val stats by PlayerHub.stats.collectAsStateWithLifecycle()
    val sort = SongSort.entries[settings.songSort.coerceIn(0, SongSort.entries.lastIndex)]
    val list = remember(songs, sort, stats.counts) { vm.sorted(songs, sort) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${list.size} songs · ${fmtTotal(list.sumOf { it.durationMs })}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Box {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .clickable { menu = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Sort, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(sort.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SongSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.label) },
                            onClick = {
                                vm.updateSettings { it.copy(songSort = s.ordinal) }
                                menu = false
                            },
                        )
                    }
                }
            }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Rounded.Schedule, "Nothing here yet", "Songs on this phone show up here.")
        }
        LazyColumn(Modifier.fillMaxSize(), state = vm.listState("songs"), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(list, key = { it.id }) { s ->
                SongRow(
                    s, current = s.id == ui.currentId, playing = ui.isPlaying, favorite = s.id in favs,
                    onClick = { vm.play(list, list.indexOf(s), "All songs") },
                    onMore = { vm.actionSong = s },
                )
            }
        }
    }
}

@Composable
private fun AlbumsPage(vm: MusicViewModel) {
    val albums by vm.albums.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${albums.size} albums", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.updateSettings { it.copy(gridAlbums = !it.gridAlbums) } }) {
                Icon(
                    if (settings.gridAlbums) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = "Switch layout", tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (settings.gridAlbums) {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), state = vm.gridState("albums"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            ) {
                items(albums, key = { it.id to it.title }) { a ->
                    AlbumCard(a, onClick = { vm.go(Route.AlbumPage(a.id, a.title)) }, width = 160.dp)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = vm.listState("albums_list"), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(albums, key = { it.id to it.title }) { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.go(Route.AlbumPage(a.id, a.title)) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(a.songs.firstOrNull()?.id ?: -1L, a.id, Modifier.size(60.dp), 200, RoundedCornerShape(8.dp), a.title)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${a.artist} · ${a.songs.size} songs", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsPage(vm: MusicViewModel) {
    val artists by vm.artists.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), state = vm.listState("artists"), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(artists, key = { it.name }) { a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(Route.ArtistPage(a.name)) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val first = a.songs.firstOrNull()
                Artwork(first?.id ?: -1L, first?.albumId ?: -1L, Modifier.size(56.dp), 200, CircleShape, a.name)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${a.albums.size} albums · ${a.songs.size} songs", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartTile(icon: ImageVector, title: String, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text("$count songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlaylistsPage(vm: MusicViewModel) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val stats by PlayerHub.stats.collectAsStateWithLifecycle()
    val smart = remember(songs, favs, stats) {
        SmartKind.entries.map { it to vm.smartSongs(it).size }
    }
    val icons = mapOf(
        SmartKind.Favorites to Icons.Rounded.Favorite,
        SmartKind.RecentlyAdded to Icons.Rounded.Schedule,
        SmartKind.MostPlayed to Icons.Rounded.TrendingUp,
        SmartKind.RecentlyPlayed to Icons.Rounded.History,
    )
    LazyColumn(Modifier.fillMaxSize(), state = vm.listState("playlists"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                smart.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (kind, n) ->
                            SmartTile(icons.getValue(kind), kind.title, n, Modifier.weight(1f)) { vm.go(Route.Smart(kind)) }
                        }
                    }
                }
            }
        }
        item { SectionHeader("Your playlists", action = "New", onAction = { vm.newPlaylistFor = emptyList() }) }
        if (playlists.isEmpty()) {
            item {
                EmptyState(
                    Icons.Rounded.Add, "No playlists yet",
                    "Make one, then add songs from any song's menu.", Modifier.padding(top = 8.dp),
                )
            }
        }
        items(playlists, key = { it.id }) { p ->
            val first = p.songIds.firstNotNullOfOrNull { vm.song(it) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(Route.PlaylistPage(p.id)) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(first?.id ?: -1L, first?.albumId ?: -1L, Modifier.size(56.dp), 200, RoundedCornerShape(8.dp), p.name)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${p.songIds.size} songs", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersPage(vm: MusicViewModel) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), state = vm.listState("folders"), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(folders, key = { it.path }) { f ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(Route.FolderPage(f.path)) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${f.songs.size} songs · ${f.path}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
