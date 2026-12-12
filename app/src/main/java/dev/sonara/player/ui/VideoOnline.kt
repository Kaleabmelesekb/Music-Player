package dev.sonara.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.mediarouter.media.MediaRouter
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.SubResult
import dev.sonara.player.data.SubSearch
import dev.sonara.player.player.CastHub
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val subLanguages = listOf(
    "en" to "English", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian", "pt" to "Portuguese",
    "ru" to "Russian", "ar" to "Arabic", "tr" to "Turkish", "hi" to "Hindi", "id" to "Indonesian", "nl" to "Dutch",
    "pl" to "Polish", "ro" to "Romanian", "el" to "Greek", "ko" to "Korean", "ja" to "Japanese", "zh" to "Chinese",
)

@Composable
fun SubSearchDialog(activity: VideoActivity, title: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(SubSearch.cleanQuery(title)) }
    var lang by remember { mutableStateOf(dev.sonara.player.player.PlayerHub.store.getString("sub_lang", "en")) }
    var subdlKey by remember { mutableStateOf(dev.sonara.player.player.PlayerHub.store.getString("subdl_key", "")) }
    var results by remember { mutableStateOf<List<SubResult>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun search() {
        busy = true
        error = null
        dev.sonara.player.player.PlayerHub.store.putString("sub_lang", lang)
        scope.launch {
            try {
                dev.sonara.player.player.PlayerHub.store.putString("subdl_key", subdlKey.trim())
                results = SubSearch.search(query.trim(), lang, subdlKey)
            } catch (e: Throwable) {
                results = null
                error = e.message ?: "Could not reach the subtitle service"
            }
            busy = false
        }
    }

    fun pick(r: SubResult) {
        busy = true
        error = null
        scope.launch {
            try {
                val (name, bytes) = SubSearch.download(r.pid)
                if (activity.applyDownloadedSubtitle(name, bytes)) onClose() else error = "That subtitle file could not be read"
            } catch (e: Throwable) {
                error = e.message ?: "Download failed"
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Find subtitles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Movie or episode") }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subLanguages.forEach { (code, name) ->
                        FilterChip(selected = lang == code, onClick = { lang = code }, label = { Text(name, maxLines = 1, softWrap = false) })
                    }
                }
                OutlinedTextField(subdlKey, { subdlKey = it }, singleLine = true, label = { Text("SubDL key (optional extra source)") }, modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodySmall)
                if (busy) Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                results?.let { list ->
                    if (list.isEmpty()) Text("Nothing found. Try fewer words, like just the title.", style = MaterialTheme.typography.bodyMedium)
                    list.take(30).forEach { r ->
                        Column(Modifier.fillMaxWidth().clickable(enabled = !busy) { pick(r) }.padding(vertical = 8.dp)) {
                            Text(r.title + if (r.year.isNotBlank()) " (${r.year})" else "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.release.isNotBlank() || r.source.isNotBlank()) Text(listOf(r.source, r.release).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { search() }, enabled = query.isNotBlank() && !busy) { Text("Search") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
fun CastDialog(onClose: () -> Unit) {
    var routes by remember { mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList()) }
    DisposableEffect(Unit) {
        val stop = CastHub.scan { routes = it }
        onDispose { stop() }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Cast to") },
        text = {
            Column {
                if (routes.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Looking for devices on this Wi-Fi…", Modifier.padding(start = 12.dp))
                    }
                }
                routes.forEach { r ->
                    Text(
                        r.name, style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.fillMaxWidth().clickable { CastHub.castTo(r); onClose() }.padding(vertical = 14.dp),
                    )
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** Fills the screen while the video plays on another device: the phone becomes the remote. */
@Composable
fun CastOverlay(title: String) {
    val cast by CastHub.state.collectAsStateWithLifecycle()
    if (!cast.connected) return
    LaunchedEffect(Unit) {
        while (true) {
            CastHub.poll()
            delay(500)
        }
    }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val dur = cast.durationMs.coerceAtLeast(1L)
    Box(Modifier.fillMaxSize().background(Color(0xFF101010)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Casting to ${cast.device}", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelLarge)
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtTime(if (scrub != null) (scrub!! * dur).toLong() else cast.positionMs), color = Color.White)
                ThinSeekBar(
                    fraction = scrub ?: (cast.positionMs.toFloat() / dur).coerceIn(0f, 1f),
                    onChange = { scrub = it },
                    onDone = { scrub?.let { CastHub.seekTo((it * dur).toLong()) }; scrub = null },
                    color = Color.White, trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text(fmtTime(cast.durationMs), color = Color.White)
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { CastHub.seekTo(cast.positionMs - 10_000) }) { Icon(Icons.Rounded.Replay10, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp)) }
                IconButton(onClick = { CastHub.togglePlay() }, modifier = Modifier.size(72.dp)) {
                    Icon(if (cast.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (cast.playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(52.dp))
                }
                IconButton(onClick = { CastHub.seekTo(cast.positionMs + 10_000) }) { Icon(Icons.Rounded.Forward10, "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { CastHub.stop() }) { Text("Stop casting", color = Color.White) }
        }
    }
}
