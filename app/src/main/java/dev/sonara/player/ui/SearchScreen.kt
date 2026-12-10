package dev.sonara.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.player.PlayerHub

@Composable
fun SearchScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val history by vm.searches.collectAsStateWithLifecycle()
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val q = query.trim()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val videoHits = remember(q, videos) {
        if (q.isEmpty()) emptyList() else videos.filter { it.title.contains(q, true) }.take(20)
    }
    val focus0 = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { try { focus0.requestFocus() } catch (_: Throwable) {} }

    val songHits = remember(q, songs) {
        if (q.length < 1) emptyList() else songs.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }.take(60)
    }
    val albumHits = remember(q, albums) {
        if (q.isEmpty()) emptyList() else albums.filter { it.title.contains(q, true) || it.artist.contains(q, true) }.take(20)
    }
    val artistHits = remember(q, artists) {
        if (q.isEmpty()) emptyList() else artists.filter { it.name.contains(q, true) }.take(20)
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Songs, albums, artists, videos") },
                leadingIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") } },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                },
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.rememberSearch(q); focus.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .focusRequester(focus0),
            )
        }

        if (q.isEmpty()) {
            if (history.isNotEmpty()) {
                item { SectionHeader("Recent searches", action = "Clear", onAction = { vm.clearSearches() }) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history, key = { it }) { h ->
                            AssistChip(
                                onClick = { query = h },
                                label = { Text(h) },
                                leadingIcon = { Icon(Icons.Rounded.History, null, Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
            } else {
                item { EmptyState(Icons.Rounded.Search, "Find anything", "Search songs, albums, artists and videos.") }
            }
        } else if (songHits.isEmpty() && albumHits.isEmpty() && artistHits.isEmpty() && videoHits.isEmpty()) {
            item { EmptyState(Icons.Rounded.Search, "Nothing found", "No matches for “$q”.") }
        } else {
            if (artistHits.isNotEmpty()) {
                item { SectionHeader("Artists") }
                items(artistHits, key = { "ar-" + it.name }) { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.rememberSearch(q); vm.go(Route.ArtistPage(a.name)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(a.songs.firstOrNull()?.id ?: -1L, a.songs.firstOrNull()?.albumId ?: -1L, Modifier.size(52.dp), size = 160, shape = CircleShape, seed = a.name)
                        Spacer(Modifier.width(14.dp))
                        androidx.compose.foundation.layout.Column {
                            Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${a.songs.size} songs", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (albumHits.isNotEmpty()) {
                item { SectionHeader("Albums") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(albumHits, key = { "al-${it.id}-${it.title}" }) { al ->
                            AlbumCard(al, onClick = { vm.rememberSearch(q); vm.go(Route.AlbumPage(al.id, al.title)) })
                        }
                    }
                }
            }
            if (videoHits.isNotEmpty()) {
                item { SectionHeader("Videos") }
                items(videoHits, key = { "v-${it.id}" }) { v ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.rememberSearch(q); dev.sonara.player.VideoActivity.start(ctx, videoHits, videoHits.indexOf(v)) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box(Modifier.size(52.dp)) {
                            Artwork(-1L, -1L, Modifier.size(52.dp), size = 64, seed = v.title)
                            Icon(Icons.Rounded.Movie, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.align(Alignment.Center))
                        }
                        Spacer(Modifier.width(14.dp))
                        androidx.compose.foundation.layout.Column {
                            Text(v.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${fmtTime(v.durationMs)} · ${v.folder.substringAfterLast('/')}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (songHits.isNotEmpty()) {
                item { SectionHeader("Songs") }
                items(songHits, key = { "s-${it.id}" }) { s ->
                    SongRow(
                        s, current = s.id == ui.currentId, playing = ui.isPlaying, favorite = s.id in favs,
                        onClick = { vm.rememberSearch(q); vm.play(songHits, songHits.indexOf(s), "Search “$q”") },
                        onMore = { vm.actionPlaylist = null; vm.actionSong = s },
                    )
                }
            }
        }
    }
}
