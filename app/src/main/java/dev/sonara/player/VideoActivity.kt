@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.sonara.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dev.sonara.player.data.Video
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.ui.SonaraTheme
import dev.sonara.player.ui.fmtTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The video player. It is its own screen with its own player so a movie never disturbs the music queue.
 * What it takes from the best video players: swipe for brightness, volume and seeking, double-tap to skip,
 * pinch to fill the screen, hold for 2x, a lock, picture-in-picture, audio and subtitle pickers, your own
 * subtitle files, and a resume point for every video. No ads, no account, no tracking.
 */
class VideoActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    /** True while the video floats in its small picture-in-picture window. */
    var pipActive by mutableStateOf(false)
        private set
    private var autoPip = true

    private val subtitlePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addSubtitle(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerHub.init(applicationContext)
        PlayerHub.player.pause() // music steps aside for the movie

        val (items, start) = buildQueue(intent)
        if (items.isEmpty()) {
            finish()
            return
        }

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.setMediaItems(items, start, 0L)
        player.prepare()
        player.playWhenReady = true
        player.skipSilenceEnabled = PlayerHub.store.loadSettings().skipSilence
        player.addListener(ResumeListener())

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()

        val settings = PlayerHub.store.loadSettings()
        autoPip = settings.autoPip
        setContent {
            SonaraTheme(settings) {
                VideoScreen(player, this)
            }
        }
    }

    // -- building the queue ----------------------------------------------------------------------------------

    private fun buildQueue(i: Intent): Pair<List<MediaItem>, Int> {
        val ids = i.getLongArrayExtra(EXTRA_IDS)
        val titles = i.getStringArrayExtra(EXTRA_TITLES)
        if (ids != null && titles != null && ids.size == titles.size && ids.isNotEmpty()) {
            val base = android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val items = ids.indices.map { n ->
                MediaItem.Builder()
                    .setMediaId(ids[n].toString())
                    .setUri(android.content.ContentUris.withAppendedId(base, ids[n]))
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(titles[n]).build())
                    .build()
            }
            return items to i.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, items.lastIndex)
        }
        val uri = i.data ?: return emptyList<MediaItem>() to 0
        var name = uri.lastPathSegment ?: "Video"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { name = it }
            }
        } catch (_: Throwable) {
        }
        // Opened from a file manager: a number that cannot clash with MediaStore ids keeps its resume point.
        val key = (1L shl 50) or (uri.toString().hashCode().toLong() and 0xffffffffL)
        val item = MediaItem.Builder()
            .setMediaId(key.toString())
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(name.substringBeforeLast('.')).build())
            .build()
        return listOf(item) to 0
    }

    // -- resume points ---------------------------------------------------------------------------------------

    private inner class ResumeListener : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            val saved = PlayerHub.store.videoPosition(id)
            if (saved > 5_000L && player.currentPosition < 2_000L) player.seekTo(saved)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) {
                val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
                PlayerHub.store.setVideoPosition(id, 0L)
                PlayerHub.store.markWatched(id)
            }
        }
    }

    fun saveProgress() {
        if (!::player.isInitialized) return
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val dur = player.duration
        val pos = player.currentPosition
        when {
            dur == C.TIME_UNSET || dur <= 0 -> Unit
            pos > dur - 10_000L -> {
                PlayerHub.store.setVideoPosition(id, 0L)
                PlayerHub.store.markWatched(id)
            }
            pos > 5_000L -> PlayerHub.store.setVideoPosition(id, pos)
        }
    }

    // -- the window ------------------------------------------------------------------------------------------

    private fun hideBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    fun brightness(): Float = window.attributes.screenBrightness.takeIf { it >= 0f } ?: 0.5f

    fun setBrightness(v: Float) {
        window.attributes = window.attributes.also { it.screenBrightness = v.coerceIn(0.02f, 1f) }
    }

    fun toggleRotation() {
        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    fun followVideoShape(size: VideoSize) {
        if (size.width <= 0 || size.height <= 0) return
        requestedOrientation = if (size.width >= size.height) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    // -- picture in picture ----------------------------------------------------------------------------------

    fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) return
        val s = player.videoSize
        val ratio = if (s.width > 0 && s.height > 0) (s.width.toFloat() / s.height).coerceIn(0.43f, 2.3f) else 16f / 9f
        try {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).roundToInt(), 1000)).build()
            )
        } catch (_: Throwable) {
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (autoPip && player.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipActive = isInPictureInPictureMode
    }

    // -- subtitles you bring yourself ------------------------------------------------------------------------

    fun pickSubtitle() = subtitlePicker.launch(arrayOf("*/*"))

    private fun addSubtitle(uri: Uri) {
        val name = uri.lastPathSegment.orEmpty().lowercase()
        val mime = when {
            name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            name.endsWith(".ttml") || name.endsWith(".xml") || name.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val cfg = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLabel(name.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Subtitles" })
            .setLanguage("und")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val index = player.currentMediaItemIndex
        val item = player.currentMediaItem ?: return
        val pos = player.currentPosition
        val keep = item.localConfiguration?.subtitleConfigurations.orEmpty()
        player.replaceMediaItem(index, item.buildUpon().setSubtitleConfigurations(keep + cfg).build())
        player.seekTo(index, pos)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
    }

    // -- lifecycle -------------------------------------------------------------------------------------------

    override fun onStop() {
        super.onStop()
        saveProgress()
        if (!::player.isInitialized) return
        if (isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.CREATED) {
            // The floating window was closed.
            player.pause()
            finishAndRemoveTask()
        } else if (!isInPictureInPictureMode) {
            player.pause()
        }
    }

    override fun onDestroy() {
        if (::player.isInitialized) {
            saveProgress()
            player.release()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_IDS = "ids"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_INDEX = "index"

        /** Opens [videos] with [index] first. Long lists are trimmed around the chosen one to stay inside the Intent size limit. */
        fun start(context: Context, videos: List<Video>, index: Int) {
            if (videos.isEmpty()) return
            val from = (index - 150).coerceAtLeast(0)
            val window = videos.subList(from, minOf(videos.size, from + 300))
            val i = Intent(context, VideoActivity::class.java)
                .putExtra(EXTRA_IDS, window.map { it.id }.toLongArray())
                .putExtra(EXTRA_TITLES, window.map { it.title }.toTypedArray())
                .putExtra(EXTRA_INDEX, index - from)
            if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)

@Composable
private fun VideoScreen(player: ExoPlayer, activity: VideoActivity) {
    var playing by remember { mutableStateOf(player.isPlaying) }
    var buffering by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(player.mediaMetadata.title?.toString().orEmpty()) }
    var speed by remember { mutableFloatStateOf(1f) }
    var tracks by remember { mutableStateOf(player.currentTracks) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var resize by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var hud by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var boosted by remember { mutableStateOf(false) }
    var speedBefore by remember { mutableFloatStateOf(1f) }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) { buffering = state == Player.STATE_BUFFERING }
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                title = mediaMetadata.title?.toString().orEmpty()
            }
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) { speed = playbackParameters.speed }
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onVideoSizeChanged(videoSize: VideoSize) { activity.followVideoShape(videoSize) }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var n = 0
            while (true) {
                position = player.currentPosition
                duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                if (++n % 20 == 0) activity.saveProgress() // about every five seconds
                kotlinx.coroutines.delay(250)
            }
        }
    }
    LaunchedEffect(controls, playing, dialog, scrub) {
        if (controls && playing && dialog == null && scrub == null) {
            kotlinx.coroutines.delay(3500)
            controls = false
        }
    }
    LaunchedEffect(hud) {
        if (hud != null) {
            kotlinx.coroutines.delay(900)
            hud = null
        }
    }

    val am = remember { activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.resizeMode = resize },
            modifier = Modifier.fillMaxSize(),
        )

        // Gesture layer: taps, hold for 2x, then one handler for drags and pinches.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(locked) {
                    detectTapGestures(
                        onTap = { controls = !controls },
                        onDoubleTap = { o ->
                            if (locked) return@detectTapGestures
                            val w = size.width
                            when {
                                o.x < w / 3f -> { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)); hud = "−10 s" }
                                o.x > w * 2f / 3f -> { player.seekTo(player.currentPosition + 10_000L); hud = "+10 s" }
                                else -> if (player.isPlaying) player.pause() else player.play()
                            }
                        },
                        onLongPress = {
                            if (locked) return@detectTapGestures
                            speedBefore = player.playbackParameters.speed
                            boosted = true
                            player.setPlaybackSpeed(2f)
                            hud = "2× speed"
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
                        val startX = first.position.x
                        var axis = 0 // 0 undecided, 1 seeking, 2 brightness or volume, 3 pinch
                        var dx = 0f
                        var dy = 0f
                        var startDist = 0f
                        var ratio = 1f
                        val seekFrom = player.currentPosition
                        var seekTo = seekFrom
                        var volFrac = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        var bright = activity.brightness()
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes
                            if (ch.none { it.pressed }) break
                            if (ch.count { it.pressed } >= 2) {
                                val dist = hypot(ch[0].position.x - ch[1].position.x, ch[0].position.y - ch[1].position.y)
                                if (axis != 3) {
                                    axis = 3
                                    startDist = dist.coerceAtLeast(1f)
                                } else {
                                    ratio = dist / startDist
                                }
                                ch.forEach { it.consume() }
                                continue
                            }
                            if (axis == 3) continue
                            val c = ch.first()
                            val d = c.positionChange()
                            dx += d.x
                            dy += d.y
                            if (axis == 0 && hypot(dx, dy) > slop * 2) axis = if (abs(dx) > abs(dy)) 1 else 2
                            when (axis) {
                                1 -> {
                                    val span = if (player.duration > 0) minOf(player.duration, 180_000L) else 90_000L
                                    seekTo = (seekFrom + (dx / width * span).toLong()).coerceIn(0L, maxOf(0L, player.duration))
                                    val diff = (seekTo - seekFrom) / 1000
                                    hud = "${if (diff >= 0) "+" else "−"}${abs(diff)} s  ·  ${fmtTime(seekTo)}"
                                    c.consume()
                                }
                                2 -> {
                                    val delta = -d.y / heightPx * 1.3f
                                    if (startX < width / 2f) {
                                        bright = (bright + delta).coerceIn(0.02f, 1f)
                                        activity.setBrightness(bright)
                                        hud = "Brightness ${(bright * 100).roundToInt()}%"
                                    } else {
                                        volFrac = (volFrac + delta).coerceIn(0f, 1f)
                                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (volFrac * max).roundToInt(), 0)
                                        hud = "Volume ${(volFrac * 100).roundToInt()}%"
                                    }
                                    c.consume()
                                }
                            }
                        }
                        when (axis) {
                            1 -> player.seekTo(seekTo)
                            3 -> when {
                                ratio > 1.15f -> { resize = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; hud = "Fill screen" }
                                ratio < 0.87f -> { resize = AspectRatioFrameLayout.RESIZE_MODE_FIT; hud = "Fit to screen" }
                            }
                        }
                    }
                },
        )

        if (buffering) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)

        hud?.let {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) { Text(it, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
        }

        // Locked: only a lock button, shown on tap.
        AnimatedVisibility(locked && controls && !activity.pipActive, Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
            IconButton(
                onClick = { locked = false; hud = "Unlocked" },
                modifier = Modifier
                    .padding(start = 28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) { Icon(Icons.Rounded.Lock, "Unlock", tint = Color.White) }
        }

        AnimatedVisibility(controls && !locked && !activity.pipActive, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // top bar
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { activity.finish() }) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Text(
                        title, color = Color.White, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { dialog = "tracks" }) { Icon(Icons.Rounded.Subtitles, "Audio and subtitles", tint = Color.White) }
                    IconButton(onClick = { activity.toggleRotation() }) { Icon(Icons.Rounded.ScreenRotation, "Rotate", tint = Color.White) }
                    IconButton(onClick = { activity.enterPip() }) { Icon(Icons.Rounded.PictureInPictureAlt, "Picture in picture", tint = Color.White) }
                }

                // bottom controls
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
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
                                thumbColor = Color.White, activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        Text(fmtTime(duration), color = Color.White, fontSize = 12.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { locked = true; controls = false; hud = "Locked" }) { Icon(Icons.Rounded.LockOpen, "Lock", tint = Color.White) }
                        IconButton(onClick = { player.seekToPreviousMediaItem() }, enabled = player.hasPreviousMediaItem()) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) }) {
                            Icon(Icons.Rounded.Replay10, "Back 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Box(
                            Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable { if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L); player.play() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (playing) "Pause" else "Play", tint = Color.Black, modifier = Modifier.size(36.dp),
                            )
                        }
                        IconButton(onClick = { player.seekTo(player.currentPosition + 10_000L) }) {
                            Icon(Icons.Rounded.Forward10, "Forward 10 seconds", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = { player.seekToNextMediaItem() }, enabled = player.hasNextMediaItem()) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        // Speed is one tap away, not buried in a menu.
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { dialog = "speed" }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Speed, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${"%.2f".format(speed).trimEnd('0').trimEnd('.')}x", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = {
                            resize = when (resize) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                            hud = when (resize) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop to fill"
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                else -> "Fit to screen"
                            }
                        }) { Icon(Icons.Rounded.AspectRatio, "Aspect ratio", tint = Color.White) }
                    }
                }
            }
        }
    }

    when (dialog) {
        "speed" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Playback speed") },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SPEEDS) { s ->
                        FilterChip(
                            selected = abs(speed - s) < 0.01f,
                            onClick = { player.setPlaybackSpeed(s); dialog = null },
                            label = { Text("${"%.2f".format(s).trimEnd('0').trimEnd('.')}x") },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
        )
        "tracks" -> TrackDialog(player, tracks, onPickFile = { dialog = null; activity.pickSubtitle() }, onClose = { dialog = null })
    }
}

/** Lets the video's own audio and subtitle tracks be chosen, or a subtitle file be brought in. */
@Composable
private fun TrackDialog(player: ExoPlayer, tracks: Tracks, onPickFile: () -> Unit, onClose: () -> Unit) {
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
    val textOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) || text.none { it.isSelected }

    fun label(g: Tracks.Group, i: Int, kind: String): String {
        val f = g.getTrackFormat(i)
        val lang = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
        val name = f.label ?: lang ?: "$kind track"
        val extra = if (kind == "Audio" && f.channelCount > 0) " · ${if (f.channelCount > 2) "${f.channelCount - 1}.1" else if (f.channelCount == 2) "stereo" else "mono"}" else ""
        return name + extra
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Audio and subtitles") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("Audio", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (audio.isEmpty()) Text("Only one audio track.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp))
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
                Text("Subtitles", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ChoiceRow("Off", textOff) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                    onClose()
                }
                text.forEach { g ->
                    for (i in 0 until g.length) {
                        ChoiceRow(label(g, i, "Subtitle"), g.isTrackSelected(i) && !textOff) {
                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                            onClose()
                        }
                    }
                }
                TextButton(onClick = onPickFile) { Text("Load a subtitle file…") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
        if (selected) Text("●", color = MaterialTheme.colorScheme.primary)
    }
}
