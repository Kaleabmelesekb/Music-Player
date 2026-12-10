@file:OptIn(androidx.media3.common.util.UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.sonara.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import dev.sonara.player.VideoActivity
import dev.sonara.player.player.PlayerHub
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
        if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

// -- audio and subtitles -----------------------------------------------------------------------------------

@Composable
fun TracksSheet(activity: VideoActivity, style: SubtitleStyle, onClose: () -> Unit, onStyle: () -> Unit) {
    val player = activity.player
    var tracks by remember { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onTracksChanged(t: Tracks) { tracks = t }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
    val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val usingExternal = activity.activeExternal >= 0
    val textOff = !usingExternal && (textDisabled || text.none { it.isSelected })

    fun label(g: Tracks.Group, i: Int, kind: String): String {
        val f = g.getTrackFormat(i)
        val lang = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
        val name = f.label ?: lang ?: "$kind ${i + 1}"
        val extra = if (kind == "Audio") buildString {
            if (f.channelCount > 0) append(" · " + when {
                f.channelCount > 2 -> "${f.channelCount - 1}.1"
                f.channelCount == 2 -> "stereo"
                else -> "mono"
            })
            f.sampleMimeType?.substringAfter('/')?.uppercase()?.let { append(" · $it") }
        } else ""
        return name + extra
    }

    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            SheetTitle("Audio")
            if (audio.isEmpty()) Text("This video has one audio track.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            audio.forEach { g ->
                for (i in 0 until g.length) {
                    ChoiceRow(label(g, i, "Audio"), g.isTrackSelected(i)) {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                        onClose()
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetTitle("Subtitles")
            ChoiceRow("Off", textOff) {
                activity.selectExternal(-1)
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                onClose()
            }
            text.forEach { g ->
                for (i in 0 until g.length) {
                    ChoiceRow(label(g, i, "Subtitle"), g.isTrackSelected(i) && !textOff && !usingExternal) {
                        activity.selectExternal(-1)
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                        onClose()
                    }
                }
            }
            activity.externalSubs.forEachIndexed { i, s ->
                ChoiceRow("File: ${s.name}", activity.activeExternal == i) { activity.selectExternal(i); onClose() }
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onClose(); activity.pickSubtitle() }) { Text("Load a subtitle file…") }
                TextButton(onClick = onStyle) { Text("Style") }
            }
            if (usingExternal) {
                SectionLabel("Timing")
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (step in listOf(-500L, -100L)) {
                        OutlinedButton(onClick = { activity.subtitleDelayMs += step }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                            Text("${step / 1000.0}")
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "%+.1f s".format(activity.subtitleDelayMs / 1000.0), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.width(64.dp), textAlign = TextAlign.Center,
                    )
                    for (step in listOf(100L, 500L)) {
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { activity.subtitleDelayMs += step }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
                            Text("+${step / 1000.0}")
                        }
                    }
                    TextButton(onClick = { activity.subtitleDelayMs = 0L }) { Text("Reset") }
                }
                Text(
                    "Positive delays show the text later. Works for loaded subtitle files.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SubtitleStyleSheet(style: SubtitleStyle, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = { style.save(); onClose() }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text("Subtitle style", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Text("Size  ${(style.size * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(value = style.size, onValueChange = { style.size = (it * 20).roundToInt() / 20f }, valueRange = 0.6f..2.2f)
            Text("Height from the bottom  ${(style.bottom * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(value = style.bottom, onValueChange = { style.bottom = (it * 100).roundToInt() / 100f }, valueRange = 0f..0.4f)
            Text("Colour", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                SubtitleStyle.Colors.forEach { c ->
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .clickable { style.color = c },
                        contentAlignment = Alignment.Center,
                    ) { if (style.color == c) Box(Modifier.size(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))) }
                }
            }
            Text("Background", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                SubtitleStyle.BackgroundNames.forEachIndexed { i, name ->
                    FilterChip(selected = style.background == i, onClick = { style.background = i }, label = { Text(name) })
                }
            }
            // A live sample so the choices are visible.
            Box(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2B2B38)).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Sample subtitle line", color = Color(style.color), fontWeight = FontWeight.SemiBold,
                    fontSize = (18 * style.size).coerceAtMost(40f).sp,
                    modifier = if (style.background == 1) Modifier.background(Color.Black.copy(alpha = 0.6f)) else Modifier,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// -- speed -------------------------------------------------------------------------------------------------

@Composable
fun SpeedSheet(speed: Float, onClose: () -> Unit) {
    val player = PlayerHub.player
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp)) {
            Text("Playback speed", style = MaterialTheme.typography.titleMedium)
            Text(
                "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x", style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { player.setPlaybackSpeed((speed - 0.05f).coerceAtLeast(0.25f)) }) { Text("−0.05") }
                Slider(
                    value = speed, onValueChange = { player.setPlaybackSpeed((it * 20).roundToInt() / 20f) },
                    valueRange = 0.25f..4f, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { player.setPlaybackSpeed((speed + 0.05f).coerceAtMost(4f)) }) { Text("+0.05") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                items(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f, 4f)) { s ->
                    FilterChip(
                        selected = abs(speed - s) < 0.01f, onClick = { player.setPlaybackSpeed(s) },
                        label = { Text("${"%.2f".format(s).trimEnd('0').trimEnd('.')}x") },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// -- queue ----------------------------------------------------------------------------------------------------

@Composable
fun VideoQueueSheet(onClose: () -> Unit) {
    val player = PlayerHub.player
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val titles = remember(ui.queueVersion) { (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaMetadata.title?.toString().orEmpty() } }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            SheetTitle("Up next")
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(titles) { i, t ->
                    ChoiceRow("${i + 1}.  $t", i == ui.currentIndex) { player.seekTo(i, 0L); player.play(); onClose() }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// -- info, sleep -------------------------------------------------------------------------------------------

@Composable
fun VideoInfoDialog(activity: VideoActivity, durationMs: Long, onClose: () -> Unit) {
    val p = activity.player
    val v = p.videoFormat
    val a = p.audioFormat
    val rows = buildList {
        add("Title" to (p.mediaMetadata.title?.toString() ?: ""))
        add("Length" to fmtTime(durationMs))
        if (v != null) {
            add("Resolution" to "${v.width}×${v.height}")
            if (v.frameRate > 0) add("Frame rate" to "${"%.2f".format(v.frameRate).trimEnd('0').trimEnd('.')} fps")
            add("Video" to listOfNotNull(v.sampleMimeType?.substringAfter('/')?.uppercase(), v.codecs).joinToString(" · "))
            if (v.bitrate > 0) add("Video bitrate" to "${v.bitrate / 1000} kbps")
        }
        if (a != null) {
            add("Audio" to listOfNotNull(a.sampleMimeType?.substringAfter('/')?.uppercase(), a.codecs).joinToString(" · "))
            if (a.channelCount > 0) add("Channels" to "${a.channelCount}")
            if (a.sampleRate > 0) add("Sample rate" to "${a.sampleRate} Hz")
            if (a.bitrate > 0) add("Audio bitrate" to "${a.bitrate / 1000} kbps")
        }
    }.filter { it.second.isNotBlank() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Video info") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { (k, value) ->
                    Column {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
fun VideoSleepDialog(onClose: () -> Unit) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val active = ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Sleep timer") },
        text = {
            Column {
                if (active) {
                    Text(
                        if (ui.sleepEndOfTrack) "Stopping after this video." else "Stopping in ${fmtTime(ui.sleepRemainingMs)}.",
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                listOf(10, 15, 30, 45, 60, 90).forEach { m ->
                    Text(
                        "$m minutes",
                        modifier = Modifier.fillMaxWidth().clickable { PlayerHub.sleepAfter(m); onClose() }.padding(vertical = 12.dp),
                    )
                }
                Text(
                    "End of this video",
                    modifier = Modifier.fillMaxWidth().clickable { PlayerHub.sleepAtEndOfTrack(); onClose() }.padding(vertical = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = { if (active) TextButton(onClick = { PlayerHub.cancelSleep(); onClose() }) { Text("Turn off") } },
    )
}

// -- more --------------------------------------------------------------------------------------------------

@Composable
private fun Tile(icon: ImageVector, label: String, sub: String? = null, active: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun MoreSheet(
    activity: VideoActivity,
    speed: Float,
    abA: Long?,
    abB: Long?,
    night: Boolean,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onAb: () -> Unit,
    onNight: () -> Unit,
) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val player = activity.player
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val sleeping = ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack
            val tiles: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Tile(Icons.Rounded.Speed, "Speed", "${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x", abs(speed - 1f) > 0.01f, m) { onOpen("speed") } },
                { m -> Tile(Icons.Rounded.Timer, "Sleep timer", if (sleeping) fmtTime(ui.sleepRemainingMs) else "Off", sleeping, m) { onOpen("sleep") } },
                { m ->
                    Tile(
                        Icons.Rounded.SwapHoriz, "A–B repeat",
                        when { abA == null -> "Set A"; abB == null -> "Set B"; else -> "On" }, abB != null, m, onAb,
                    )
                },
                { m ->
                    Tile(
                        if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Loop",
                        when (ui.repeat) { Player.REPEAT_MODE_ONE -> "This video"; Player.REPEAT_MODE_ALL -> "All"; else -> "Off" },
                        ui.repeat != Player.REPEAT_MODE_OFF, m,
                    ) {
                        player.repeatMode = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                    }
                },
                { m -> Tile(Icons.Rounded.NightsStay, "Night mode", if (night) "On" else "Off", night, m) { onNight() } },
                { m ->
                    Tile(Icons.Rounded.Headphones, "Background", if (activity.backgroundPlay) "Sound keeps on" else "Off", activity.backgroundPlay, m) {
                        activity.backgroundPlay = !activity.backgroundPlay
                    }
                },
                { m -> Tile(Icons.Rounded.ScreenRotation, "Rotate", null, false, m) { onClose(); activity.toggleRotation() } },
                { m -> Tile(Icons.Rounded.PictureInPictureAlt, "Pop-out", null, false, m) { onClose(); activity.enterPip() } },
                { m -> Tile(Icons.Rounded.TextFields, "Subtitle style", null, false, m) { onOpen("style") } },
                { m -> Tile(Icons.Rounded.PlaylistPlay, "Up next", "${player.mediaItemCount}", false, m) { onOpen("queue") } },
                { m -> Tile(Icons.Rounded.Info, "Info", null, false, m) { onOpen("info") } },
                { m -> Tile(Icons.Rounded.Share, "Share", null, false, m) { onClose(); activity.shareCurrent() } },
            )
            tiles.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> t(Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
