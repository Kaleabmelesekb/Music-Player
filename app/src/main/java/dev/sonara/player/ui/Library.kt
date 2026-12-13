@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.sonara.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import dev.sonara.player.data.AlbumSort
import dev.sonara.player.data.ArtistSort
import dev.sonara.player.data.SongSort
import dev.sonara.player.player.PlayerHub
import kotlinx.coroutines.launch

private val TabNames = listOf("Songs", "Albums", "Artists", "Playlists", "Folders", "Genres")

/** The order the sort sheet lists the song sorts in. */
private val SongSortOrder = listOf(SongSort.Title, SongSort.Album, SongSort.Artist, SongSort.Year, SongSort.Recent, SongSort.Longest, SongSort.MostPlayed)

@Composable
fun LibraryScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(initialPage = vm.libraryPage, pageCount = { TabNames.size })
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { vm.libraryPage = it } }
    val scope = rememberCoroutineScope()
    val tabState = rememberLazyListState()
    LaunchedEffect(pager.currentPage) { tabState.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }
    Column(modifier) {
        Spacer(Modifier.height(2.dp))
        LazyRow(state = tabState, contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(TabNames.size) { i ->
                val sel = pager.currentPage == i
                Column(
                    Modifier
                        .width(IntrinsicSize.Max)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        TabNames[i],
                        style = MaterialTheme.typography.titleMedium,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (sel) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(MaterialTheme.colorScheme.outlineVariant))
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
            when (page) {
                0 -> SongsPage(vm)
                1 -> AlbumsPage(vm)
                2 -> ArtistsPage(vm)
                3 -> PlaylistsPage(vm)
                4 -> FoldersPage(vm)
                else -> GenresPage(vm)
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
    val rev = vm.lib.songRev.v
    val skip = vm.lib.skipFillers.v
    val list = remember(songs, sort, rev, skip, stats.counts) { vm.sorted(songs, sort, rev, skip) }
    var sheet by remember { mutableStateOf(false) }
    if (sheet) {
        SortSheet(
            SongSortOrder.map { it.label }, SongSortOrder.indexOf(sort), rev, vm.lib.skipFillers,
            onPick = { i, r ->
                vm.updateSettings { it.copy(songSort = SongSortOrder[i].ordinal) }
                vm.lib.songRev.v = r
                sheet = false
            },
            onDismiss = { sheet = false },
        )
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PageHeader(
                "${list.size} Songs", sort.label, rev, onSort = { sheet = true },
                menu = {
                    LibMenu(
                        onShuffle = { vm.shuffle(list, "All songs") }, onSort = { sheet = true }, grid = null,
                        albumArtists = null, onAlbumArtistsChanged = {}, onSettings = { vm.go(Route.Settings) },
                    )
                },
            )
            if (list.isEmpty()) {
                EmptyState(Icons.Rounded.Schedule, "Nothing here yet", "Songs on this phone show up here.")
            }
            LazyColumn(Modifier.fillMaxSize(), state = vm.listState("songs"), contentPadding = PaddingValues(bottom = 88.dp)) {
                items(list, key = { it.id }) { s ->
                    SongRowV(vm, s, list, "All songs", ui, favs)
                }
            }
        }
        if (list.isNotEmpty() && !vm.selecting) {
            ShuffleFab({ vm.shuffle(list, "All songs") }, Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 18.dp))
        }
    }
}

@Composable
private fun AlbumsPage(vm: MusicViewModel) {
    val albums by vm.albums.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val lib = vm.lib
    val sort = AlbumSort.entries[lib.albumSort.v.coerceIn(0, AlbumSort.entries.lastIndex)]
    val rev = lib.albumRev.v
    val skip = lib.skipFillers.v
    val list = remember(albums, sort, rev, skip) { vm.sortedAlbums(albums, sort, rev, skip) }
    var sheet by remember { mutableStateOf(false) }
    if (sheet) {
        SortSheet(
            AlbumSort.entries.map { it.label }, sort.ordinal, rev, lib.skipFillers,
            onPick = { i, r -> lib.albumSort.v = i; lib.albumRev.v = r; sheet = false },
            onDismiss = { sheet = false },
        )
    }
    val prefs = remember { GridPrefs(lib.albumCols, lib.albumRound, lib.albumList) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "${list.size} Albums", sort.label, rev, onSort = { sheet = true },
            menu = {
                LibMenu(
                    onShuffle = { vm.shuffle(songs, "All songs") }, onSort = { sheet = true }, grid = prefs,
                    albumArtists = null, onAlbumArtistsChanged = {}, onSettings = { vm.go(Route.Settings) },
                )
            },
        )
        if (!lib.albumList.v) {
            val cols = wideCols(lib.albumCols.v.coerceIn(1, 4))
            LazyVerticalGrid(
                GridCells.Fixed(cols), Modifier.fillMaxSize(), state = vm.gridState("albums"),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp),
            ) {
                items(list, key = { it.id to it.title }) { a ->
                    LibTile(
                        a.title, "${a.artist} • ${a.songs.size} ${if (a.songs.size == 1) "Song" else "Songs"}",
                        lib.albumRound.v, onClick = { vm.go(Route.AlbumPage(a.id, a.title)) },
                    ) { m, shape ->
                        Artwork(a.songs.firstOrNull()?.id ?: -1L, a.id, m, if (cols <= 2) 500 else 300, shape, a.title)
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = vm.listState("albums_list"), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.id to it.title }) { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.go(Route.AlbumPage(a.id, a.title)) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(
                            a.songs.firstOrNull()?.id ?: -1L, a.id, Modifier.size(60.dp), 200,
                            if (lib.albumRound.v) CircleShape else RoundedCornerShape(8.dp), a.title,
                        )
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
    val songs by vm.songs.collectAsStateWithLifecycle()
    val lib = vm.lib
    val sort = ArtistSort.entries[lib.artistSort.v.coerceIn(0, ArtistSort.entries.lastIndex)]
    val rev = lib.artistRev.v
    val skip = lib.skipFillers.v
    val list = remember(artists, sort, rev, skip) { vm.sortedArtists(artists, sort, rev, skip) }
    var sheet by remember { mutableStateOf(false) }
    if (sheet) {
        SortSheet(
            ArtistSort.entries.map { it.label }, sort.ordinal, rev, lib.skipFillers,
            onPick = { i, r -> lib.artistSort.v = i; lib.artistRev.v = r; sheet = false },
            onDismiss = { sheet = false },
        )
    }
    val prefs = remember { GridPrefs(lib.artistCols, lib.artistRound, lib.artistList) }
    fun sub(a: dev.sonara.player.data.Artist) =
        "${a.albums.size} ${if (a.albums.size == 1) "Album" else "Albums"} • ${a.songs.size} ${if (a.songs.size == 1) "Song" else "Songs"}"
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "${list.size} Artists", sort.label, rev, onSort = { sheet = true },
            menu = {
                LibMenu(
                    onShuffle = { vm.shuffle(songs, "All songs") }, onSort = { sheet = true }, grid = prefs,
                    albumArtists = lib.albumArtists, onAlbumArtistsChanged = { vm.regroupArtists() },
                    onSettings = { vm.go(Route.Settings) },
                )
            },
        )
        if (!lib.artistList.v) {
            val cols = wideCols(lib.artistCols.v.coerceIn(1, 4))
            LazyVerticalGrid(
                GridCells.Fixed(cols), Modifier.fillMaxSize(), state = vm.gridState("artists"),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 24.dp),
            ) {
                items(list, key = { it.name }) { a ->
                    LibTile(a.name, sub(a), lib.artistRound.v, onClick = { vm.go(Route.ArtistPage(a.name)) }) { m, shape ->
                        ArtistArt(a, m, shape, if (cols <= 2) 500 else 300)
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = vm.listState("artists"), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.name }) { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.go(Route.ArtistPage(a.name)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val first = a.songs.firstOrNull()
                        Artwork(
                            first?.id ?: -1L, first?.albumId ?: -1L, Modifier.size(56.dp), 200,
                            if (lib.artistRound.v) CircleShape else RoundedCornerShape(8.dp), a.name,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sub(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenresPage(vm: MusicViewModel) {
    val genres by vm.genres.collectAsStateWithLifecycle()
    if (genres.size <= 1 && genres.firstOrNull()?.name.let { it == null || it == "Unknown genre" }) {
        EmptyState(Icons.Rounded.Schedule, "No genres yet", "Genres come from the tags in your files. Add them with Edit tags in a song's menu.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = vm.listState("genres"), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(genres, key = { it.name }) { g ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(Route.GenrePage(g.name)) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val first = g.songs.firstOrNull()
                Artwork(first?.id ?: -1L, first?.albumId ?: -1L, Modifier.size(56.dp), 200, RoundedCornerShape(8.dp), g.name)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${g.songs.size} ${if (g.songs.size == 1) "Song" else "Songs"}", style = MaterialTheme.typography.bodySmall,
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
            var menu by remember { mutableStateOf(false) }
            Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = { vm.go(Route.FolderPage(f.path)) }, onLongClick = { menu = true })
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
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Hide folder in private vault") }, onClick = { menu = false; vm.withVault { vm.hideSongFolder(f.path) } })
            }
            }
        }
    }
}
