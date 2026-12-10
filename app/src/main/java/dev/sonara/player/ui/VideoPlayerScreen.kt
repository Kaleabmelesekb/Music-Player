@file:OptIn(androidx.media3.common.util.UnstableApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.sonara.player.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.media.AudioManager
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.Subtitles
import dev.sonara.player.player.PlayerHub
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Everything shown on top of the picture that is not a control: seek time, side bars, skip bubbles. */
private sealed interface Hud {
    data class Message(val text: String) : Hud
    data class Seek(val to: Long, val diffSec: Long) : Hud
    data class Bar(val icon: ImageVector, val fraction: Float, val label: String, val left: Boolean) : Hud
    data class Skip(val seconds: Int, val forward: Boolean) : Hud
}

/** The look of subtitles, shared by the player's own and by loaded files. */
class SubtitleStyle(size: Float, color: Int, background: Int, bottom: Float) {
    var size by mutableFloatStateOf(size)
    var color by mutableIntStateOf(color)
    var background by mutableIntStateOf(background)
    var bottom by mutableFloatStateOf(bottom)

    fun save() {
        val s = PlayerHub.store
        s.putFloat("sub_size", size)
        s.putInt("sub_color", color)
        s.putInt("sub_bg", background)
        s.putFloat("sub_bottom", bottom)
    }

    companion object {
        val Colors = listOf(0xFFFFFFFF.toInt(), 0xFFFFE066.toInt(), 0xFF7FE7FF.toInt(), 0xFF9CFF9C.toInt())
        val BackgroundNames = listOf("Outline", "Box", "None")
        fun load(): SubtitleStyle {
            val s = PlayerHub.store
            return SubtitleStyle(s.getFloat("sub_size", 1f), s.getInt("sub_color", Colors[0]), s.getInt("sub_bg", 0), s.getFloat("sub_bottom", 0.08f))
        }
    }
}

@Composable
fun VideoPlayerScreen(activity: VideoActivity) {
    val player = activity.player
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val config = LocalConfiguration.current
    val compact = config.screenWidthDp < 520

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var resize by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var boosted by remember { mutableStateOf(false) }
    var speedBefore by remember { mutableFloatStateOf(1f) }
    var abA by remember { mutableStateOf<Long?>(null) }
    var abB by remember { mutableStateOf<Long?>(null) }
    var night by remember { mutableStateOf(false) }
    var showRemaining by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    val subStyle = remember { SubtitleStyle.load() }
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val seekStep = remember { PlayerHub.store.loadSettings().seekStepSec.coerceIn(3, 60) * 1000L }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var n = 0
            while (true) {
                position = player.currentPosition
                duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                val a = abA
                val b = abB
                if (a != null && b != null && position >= b) player.seekTo(a)
                if (++n % (if (abB != null) 60 else 20) == 0) activity.saveProgress()
                delay(if (abB != null) 80L else 250L)
            }
        }
    }
    LaunchedEffect(Unit) {
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        while (true) {
            clock = fmt.format(Date())
            battery = try {
                (ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            } catch (_: Throwable) {
                -1
            }
            delay(20_000)
        }
    }
    LaunchedEffect(controls, ui.isPlaying, sheet, scrub) {
        if (controls && ui.isPlaying && sheet == null && scrub == null) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(hud) {
        if (hud != null) {
            delay(if (hud is Hud.Skip) 650L else 900L)
            hud = null
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The picture. Pinch-zoom and pan are applied to this layer only, so the controls stay put.
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    this.player = PlayerHub.player
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(AColor.BLACK)
                }
            },
            update = { v ->
                v.resizeMode = resize
                v.subtitleView?.apply {
                    val fg = subStyle.color
                    when (subStyle.background) {
                        1 -> setStyle(CaptionStyleCompat(fg, 0x99000000.toInt(), AColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_NONE, AColor.BLACK, null))
                        2 -> setStyle(CaptionStyleCompat(fg, AColor.TRANSPARENT, AColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_NONE, AColor.BLACK, null))
                        else -> setStyle(CaptionStyleCompat(fg, AColor.TRANSPARENT, AColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_OUTLINE, AColor.BLACK, null))
                    }
                    setFractionalTextSize(0.0533f * subStyle.size)
                    setBottomPaddingFraction(subStyle.bottom)
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = panX; translationY = panY },
        )

        // Loaded subtitle files are drawn here, which is what makes delay and the same style for every file possible.
        val ext = activity.externalSubs.getOrNull(activity.activeExternal)
        if (ext != null) {
            val lines = Subtitles.activeAt(ext.cues, position, activity.subtitleDelayMs)
            if (lines.isNotEmpty()) {
                Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.BottomCenter) {
                    val boxed = subStyle.background == 1
                    Text(
                        lines.joinToString("\n") { it.text },
                        textAlign = TextAlign.Center,
                        color = Color(subStyle.color),
                        style = TextStyle(
                            fontSize = (20 * subStyle.size).sp, lineHeight = (26 * subStyle.size).sp, fontWeight = FontWeight.SemiBold,
                            shadow = if (subStyle.background == 0) Shadow(Color.Black, blurRadius = 8f) else null,
                        ),
                        modifier = Modifier
                            .padding(bottom = (config.screenHeightDp * subStyle.bottom).dp)
                            .then(if (boxed) Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 2.dp) else Modifier),
                    )
                }
            }
        }

        if (night) Box(Modifier.fillMaxSize().background(Color(0xFFFF9A3C).copy(alpha = 0.16f)))

        // Gestures: taps, then one handler for swipes and pinches.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(locked, seekStep) {
                    detectTapGestures(
                        onTap = { controls = !controls },
                        onDoubleTap = { o ->
                            if (locked) return@detectTapGestures
                            val w = size.width
                            val step = seekStep
                            when {
                                o.x < w / 3f -> {
                                    player.seekTo((player.currentPosition - step).coerceAtLeast(0L))
                                    val prev = hud
                                    val total = if (prev is Hud.Skip && !prev.forward) prev.seconds + (step / 1000).toInt() else (step / 1000).toInt()
                                    hud = Hud.Skip(total, false)
                                }
                                o.x > w * 2f / 3f -> {
                                    player.seekTo(player.currentPosition + step)
                                    val prev = hud
                                    val total = if (prev is Hud.Skip && prev.forward) prev.seconds + (step / 1000).toInt() else (step / 1000).toInt()
                                    hud = Hud.Skip(total, true)
                                }
                                else -> if (player.isPlaying) player.pause() else player.play()
                            }
                        },
                        onLongPress = {
                            if (locked) return@detectTapGestures
                            speedBefore = player.playbackParameters.speed
                            boosted = true
                            player.setPlaybackSpeed(2f)
                            hud = Hud.Message("2× speed")
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (boosted) {
                                boosted = false
                                player.setPlaybackSpeed(speedBefore)
                            }
                        },
                    )
                }
                .pointerInput(locked) {
                    if (locked) return@pointerInput
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        val heightPx = size.height.toFloat()
                        val edge = 28.dp.toPx()
                        // A swipe that starts at the very edge belongs to the system's back and home gestures.
                        val fromEdge = first.position.x < edge || first.position.x > width - edge ||
                            first.position.y < edge || first.position.y > heightPx - edge
                        var axis = if (fromEdge) -1 else 0 // -1 ignore, 0 undecided, 1 seek, 2 brightness or volume, 3 pinch
                        var dx = 0f
                        var dy = 0f
                        var startDist = 0f
                        var startZoom = zoom
                        var lastCentroidX = 0f
                        var lastCentroidY = 0f
                        val seekFrom = player.currentPosition
                        var seekTo = seekFrom
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        // Volume goes from 0 to 200%: the stream covers the first half, the loudness boost the second.
                        var level = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol + activity.boost
                        var bright = activity.brightness()
                        val slop = viewConfiguration.touchSlop
                        val startX = first.position.x
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes
                            if (ch.none { it.pressed }) break
                            if (ch.count { it.pressed } >= 2) {
                                val p0 = ch[0].position
                                val p1 = ch[1].position
                                val dist = hypot(p0.x - p1.x, p0.y - p1.y)
                                val cx = (p0.x + p1.x) / 2
                                val cy = (p0.y + p1.y) / 2
                                if (axis != 3) {
                                    axis = 3
                                    startDist = dist.coerceAtLeast(1f)
                                    startZoom = zoom
                                    lastCentroidX = cx
                                    lastCentroidY = cy
                                } else {
                                    zoom = (startZoom * dist / startDist).coerceIn(1f, 6f)
                                    val maxX = (zoom - 1f) * width / 2f
                                    val maxY = (zoom - 1f) * heightPx / 2f
                                    panX = (panX + cx - lastCentroidX).coerceIn(-maxX, maxX)
                                    panY = (panY + cy - lastCentroidY).coerceIn(-maxY, maxY)
                                    lastCentroidX = cx
                                    lastCentroidY = cy
                                    hud = Hud.Message("${(zoom * 100).roundToInt()}%")
                                }
                                ch.forEach { it.consume() }
                                continue
                            }
                            if (axis == 3 || axis == -1) continue
                            val c = ch.first()
                            val d = c.positionChange()
                            dx += d.x
                            dy += d.y
                            if (axis == 0 && hypot(dx, dy) > slop * 2) axis = if (abs(dx) > abs(dy)) 1 else 2
                            when (axis) {
                                1 -> {
                                    val span = if (player.duration > 0) minOf(player.duration, 240_000L) else 90_000L
                                    seekTo = (seekFrom + (dx / width * span).toLong()).coerceIn(0L, maxOf(0L, player.duration))
                                    hud = Hud.Seek(seekTo, (seekTo - seekFrom) / 1000)
                                    c.consume()
                                }
                                2 -> {
                                    val delta = -d.y / heightPx * 1.4f
                                    if (startX < width / 2f) {
                                        bright = (bright + delta).coerceIn(0.01f, 1f)
                                        activity.setBrightness(bright)
                                        hud = Hud.Bar(Icons.Rounded.Brightness6, bright, "${(bright * 100).roundToInt()}%", true)
                                    } else {
                                        level = (level + delta * 2f).coerceIn(0f, 2f)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (minOf(level, 1f) * maxVol).roundToInt(), 0)
                                        activity.boost = (level - 1f).coerceAtLeast(0f)
                                        hud = Hud.Bar(
                                            if (level <= 0.001f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                            level / 2f, "${(level * 100).roundToInt()}%", false,
                                        )
                                    }
                                    c.consume()
                                }
                            }
                        }
                        if (axis == 1) player.seekTo(seekTo)
                    }
                },
        )

        if (ui.buffering && activity.errorText == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)

        activity.errorText?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(msg, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { activity.retry() }) { Text("Try again") }
                    if (player.hasNextMediaItem()) Button(onClick = { player.seekToNextMediaItem() }) { Text("Next video") }
                }
            }
        }

        HudLayer(hud)

        // Locked: only a lock button, shown on tap.
        AnimatedVisibility(locked && controls && !activity.pipActive, Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
            IconButton(
                onClick = { locked = false; hud = Hud.Message("Unlocked") },
                modifier = Modifier.padding(start = 28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
            ) { Icon(Icons.Rounded.Lock, "Unlock", tint = Color.White) }
        }

        AnimatedVisibility(controls && !locked && !activity.pipActive, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // top bar
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { activity.finish() }) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(ui.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (player.mediaItemCount > 1) {
                            Text("${player.currentMediaItemIndex + 1} of ${player.mediaItemCount}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                        }
                    }
                    if (!compact) {
                        Text(
                            listOf(clock, if (battery >= 0) "$battery%" else "").filter { it.isNotBlank() }.joinToString("  ·  "),
                            color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                    IconButton(onClick = { sheet = "tracks" }) { Icon(Icons.Rounded.Audiotrack, "Audio and subtitles", tint = Color.White) }
                    IconButton(onClick = { sheet = "tracks" }) { Icon(Icons.Rounded.ClosedCaption, "Subtitles", tint = if (activity.activeExternal >= 0) MaterialTheme.colorScheme.primary else Color.White) }
                    IconButton(onClick = { sheet = "more" }) { Icon(Icons.Rounded.MoreVert, "More", tint = Color.White) }
                }

                // bottom: seek bar, then the buttons
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    val dur = duration.coerceAtLeast(1L)
                    val shown = scrub ?: (position.toFloat() / dur).coerceIn(0f, 1f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtTime(if (scrub != null) (scrub!! * dur).toLong() else position), color = Color.White, fontSize = 12.sp)
                        Slider(
                            value = shown,
                            onValueChange = { scrub = it },
                            onValueChangeFinished = {
                                scrub?.let { player.seekTo((it * dur).toLong()) }
                                scrub = null
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        Text(
                            if (showRemaining) "-" + fmtTime((duration - position).coerceAtLeast(0L)) else fmtTime(duration),
                            color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.clickable { showRemaining = !showRemaining },
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { locked = true; controls = false; hud = Hud.Message("Locked") }) { Icon(Icons.Rounded.LockOpen, "Lock", tint = Color.White) }
                        if (!compact) {
                            Row(
                                Modifier.clip(RoundedCornerShape(20.dp)).clickable { sheet = "speed" }.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Speed, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(speedLabel(ui.speed), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = { player.seekToPreviousMediaItem() }, enabled = player.hasPreviousMediaItem()) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        if (!compact) {
                            IconButton(onClick = { player.seekTo((player.currentPosition - seekStep).coerceAtLeast(0L)) }) {
                                Icon(Icons.Rounded.Replay10, "Back", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Box(
                            Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable {
                                    if (player.isPlaying) player.pause() else {
                                        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                                        player.play()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (ui.isPlaying) "Pause" else "Play", tint = Color.Black, modifier = Modifier.size(36.dp))
                        }
                        if (!compact) {
                            IconButton(onClick = { player.seekTo(player.currentPosition + seekStep) }) {
                                Icon(Icons.Rounded.Forward10, "Forward", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        IconButton(onClick = { player.seekToNextMediaItem() }, enabled = player.hasNextMediaItem()) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = {
                            zoom = 1f; panX = 0f; panY = 0f
                            resize = when (resize) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                            hud = Hud.Message(
                                when (resize) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop to fill"
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                    else -> "Fit to screen"
                                }
                            )
                        }) { Icon(Icons.Rounded.AspectRatio, "Aspect ratio", tint = Color.White) }
                    }
                }
            }
        }
    }

    // sheets
    when (sheet) {
        "tracks" -> TracksSheet(activity, subStyle, onClose = { sheet = null }, onStyle = { sheet = "style" })
        "style" -> SubtitleStyleSheet(subStyle, onClose = { sheet = null })
        "speed" -> SpeedSheet(ui.speed, onClose = { sheet = null })
        "queue" -> VideoQueueSheet(onClose = { sheet = null })
        "info" -> VideoInfoDialog(activity, duration, onClose = { sheet = null })
        "sleep" -> VideoSleepDialog(onClose = { sheet = null })
        "more" -> MoreSheet(
            activity = activity,
            speed = ui.speed,
            abA = abA, abB = abB,
            night = night,
            onClose = { sheet = null },
            onOpen = { sheet = it },
            onAb = {
                when {
                    abA == null -> { abA = player.currentPosition; hud = Hud.Message("A set at ${fmtTime(abA!!)}") }
                    abB == null -> {
                        val t = player.currentPosition
                        if (t > abA!! + 500) { abB = t; hud = Hud.Message("Repeating A–B") } else hud = Hud.Message("B must be after A")
                    }
                    else -> { abA = null; abB = null; hud = Hud.Message("A–B repeat off") }
                }
                sheet = null
            },
            onNight = { night = !night },
        )
    }
}

private fun speedLabel(s: Float) = "${"%.2f".format(s).trimEnd('0').trimEnd('.')}x"

@Composable
private fun androidx.compose.foundation.layout.BoxScope.HudLayer(hud: Hud?) {
    when (hud) {
        is Hud.Message -> HudPill(hud.text, Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
        is Hud.Seek -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                fmtTime(hud.to), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)),
            )
            Text(
                "${if (hud.diffSec >= 0) "+" else "−"}${abs(hud.diffSec)} s", color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)),
            )
        }
        is Hud.Bar -> {
            Column(
                Modifier
                    .align(if (hud.left) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 36.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(vertical = 14.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(hud.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.height(120.dp).width(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f))) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(hud.fraction.coerceIn(0.02f, 1f))
                            .background(Color.White),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Icon(hud.icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        is Hud.Skip -> {
            Row(
                Modifier
                    .align(if (hud.forward) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 48.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hud.forward) Icon(Icons.Rounded.FastRewind, null, tint = Color.White)
                Text("${hud.seconds} s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 8.dp))
                if (hud.forward) Icon(Icons.Rounded.FastForward, null, tint = Color.White)
            }
        }
        null -> Unit
    }
}

@Composable
private fun HudPill(text: String, modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Suppress("unused")
private fun isLandscape(c: Configuration) = c.orientation == Configuration.ORIENTATION_LANDSCAPE
