package dev.sonara.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sonara.player.data.LyricsFetcher
import dev.sonara.player.data.Song
import dev.sonara.player.data.UNKNOWN_ARTIST
import kotlinx.coroutines.launch

/**
 * Looks lyrics up and always shows what it searched for, so a wrong or messy tag can be fixed on the spot. It starts
 * with the song's own title and artist; change either box and search again.
 */
@Composable
fun LyricsSearchDialog(song: Song, onPick: (String) -> Unit, onClose: () -> Unit) {
    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(if (song.artist == UNKNOWN_ARTIST) "" else song.artist) }
    var hits by remember(song.id) { mutableStateOf<List<LyricsFetcher.LyricHit>?>(null) }
    var busy by remember(song.id) { mutableStateOf(false) }
    var error by remember(song.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun run() {
        busy = true
        error = null
        scope.launch {
            try {
                hits = LyricsFetcher.search(title.trim(), artist.trim(), song.durationMs)
            } catch (_: Throwable) {
                hits = null
                error = "Could not reach the lyrics service. Check your connection."
            }
            busy = false
        }
    }
    LaunchedEffect(song.id) { run() }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Find lyrics") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Track name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, singleLine = true, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth())
                if (busy) Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                hits?.let { list ->
                    if (list.isEmpty() && !busy) {
                        Text("Nothing found for that. Try the name without extras, or only the artist's main name.", style = MaterialTheme.typography.bodyMedium)
                    }
                    list.forEach { h ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(h.text) }.padding(vertical = 8.dp)) {
                            Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(h.artist, h.album, if (h.durationMs > 0) fmtTime(h.durationMs) else "", if (h.synced) "Synced" else "Plain")
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { run() }, enabled = !busy && (title.isNotBlank() || artist.isNotBlank())) { Text("Search") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}
