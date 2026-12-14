package dev.sonara.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.ui.SonaraTheme
import dev.sonara.player.ui.ThinSlider
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/** Which files go to the second engine, and how the app hands them over. */
object VlcSupport {
    /** Formats the built-in player has no reader for; they are sent here as soon as they are opened. */
    val onlyHere = setOf(
        "wmv", "asf", "wma", "rm", "rmvb", "ra", "ape", "wv", "tta", "mpc", "dsf", "dff",
        "mod", "s3m", "it", "xm", "mtm", "umx", "voc", "nut", "pva", "amv", "dvr-ms",
    )

    /** 0 = automatic (VLC only when the built-in player cannot play a file), 1 = never, 2 = always. */
    fun mode(): Int = PlayerHub.store.getInt("video_engine", 0)

    fun setMode(m: Int) = PlayerHub.store.putInt("video_engine", m)

    fun start(context: Context, items: List<MediaItem>, index: Int, startMs: Long) {
        val usable = items.filter { it.localConfiguration?.uri != null }
        if (usable.isEmpty()) return
        val i = Intent(context, VlcVideoActivity::class.java)
            .putExtra("uris", usable.map { it.localConfiguration!!.uri.toString() }.toTypedArray())
            .putExtra("titles", usable.map { it.mediaMetadata.title?.toString() ?: "" }.toTypedArray())
            .putExtra("ids", usable.map { PlayerHub.videoIdOf(it.mediaId) ?: -1L }.toLongArray())
            .putExtra("index", index.coerceIn(0, usable.lastIndex))
            .putExtra("start", startMs)
        if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }

    fun startOne(context: Context, uri: Uri, title: String) {
        val i = Intent(context, VlcVideoActivity::class.java)
            .putExtra("uris", arrayOf(uri.toString()))
            .putExtra("titles", arrayOf(title))
            .putExtra("ids", longArrayOf(-1L))
        if (context !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }
}

/**
 * The second engine: VLC's own player, for the files the built-in one cannot read (Windows Media, RealMedia, Monkey's Audio,
 * old DivX and so on). It has simple controls: play, seek, double-tap to skip, audio and subtitle tracks, speed and picture size.
 */
class VlcVideoActivity : ComponentActivity() {
    private var libVlc: LibVLC? = null
    private var vlc: MediaPlayer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var uris: List<Uri> = emptyList()
    private var titles: List<String> = emptyList()
    private var ids: LongArray = LongArray(0)
    private var index = 0
    private var pendingStart = 0L

    private var playing by mutableStateOf(false)
    private var buffering by mutableStateOf(true)
    private var posMs by mutableLongStateOf(0L)
    private var lenMs by mutableLongStateOf(0L)
    private var title by mutableStateOf("")
    private var error by mutableStateOf<String?>(null)
    private var audioTracks by mutableStateOf<List<Pair<Int, String>>>(emptyList())
    private var subTracks by mutableStateOf<List<Pair<Int, String>>>(emptyList())
    private var audioSel by mutableIntStateOf(-1)
    private var subSel by mutableIntStateOf(-1)
    private var speed by mutableFloatStateOf(1f)
    private var scaleIdx by mutableIntStateOf(0)

    private val scales = listOf(
        "Fit" to MediaPlayer.ScaleType.SURFACE_BEST_FIT,
        "Fill" to MediaPlayer.ScaleType.SURFACE_FILL,
        "16:9" to MediaPlayer.ScaleType.SURFACE_16_9,
        "4:3" to MediaPlayer.ScaleType.SURFACE_4_3,
        "Original" to MediaPlayer.ScaleType.SURFACE_ORIGINAL,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerHub.init(applicationContext)
        val u = intent.getStringArrayExtra("uris") ?: emptyArray()
        if (u.isEmpty()) {
            finish()
            return
        }
        uris = u.map { Uri.parse(it) }
        titles = intent.getStringArrayExtra("titles")?.toList() ?: emptyList()
        ids = intent.getLongArrayExtra("ids") ?: LongArray(uris.size) { -1L }
        index = intent.getIntExtra("index", 0).coerceIn(0, uris.lastIndex)
        pendingStart = intent.getLongExtra("start", 0L)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let {
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsetsCompat.Type.systemBars())
        }

        val lib = LibVLC(this, arrayListOf("--audio-time-stretch"))
        libVlc = lib
        val p = MediaPlayer(lib)
        vlc = p
        p.setEventListener { ev ->
            when (ev.type) {
                MediaPlayer.Event.Playing -> {
                    playing = true
                    buffering = false
                    refreshTracks()
                    if (pendingStart > 0L) {
                        p.time = pendingStart
                        pendingStart = 0L
                    }
                }
                MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> playing = false
                MediaPlayer.Event.EndReached -> {
                    markFinished()
                    if (index < uris.lastIndex) open(index + 1) else finish()
                }
                MediaPlayer.Event.EncounteredError -> {
                    buffering = false
                    error = "Neither engine can play this file."
                }
                MediaPlayer.Event.TimeChanged -> posMs = ev.timeChanged
                MediaPlayer.Event.LengthChanged -> lenMs = ev.lengthChanged
                MediaPlayer.Event.Buffering -> buffering = ev.buffering < 100f
                MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> refreshTracks()
            }
        }

        setContent {
            SonaraTheme(PlayerHub.store.loadSettings()) { Screen() }
        }
    }

    private fun refreshTracks() {
        val p = vlc ?: return
        audioTracks = p.audioTracks?.map { it.id to it.name } ?: emptyList()
        subTracks = p.spuTracks?.map { it.id to it.name } ?: emptyList()
        audioSel = p.audioTrack
        subSel = p.spuTrack
    }

    private fun open(n: Int) {
        val p = vlc ?: return
        val lib = libVlc ?: return
        saveProgress()
        index = n.coerceIn(0, uris.lastIndex)
        error = null
        buffering = true
        posMs = 0L
        lenMs = 0L
        audioTracks = emptyList()
        subTracks = emptyList()
        title = titles.getOrElse(index) { "" }
        val uri = uris[index]
        try {
            pfd?.close()
        } catch (_: Throwable) {
        }
        pfd = null
        try {
            val media = if (uri.scheme == "content") {
                val d = contentResolver.openFileDescriptor(uri, "r") ?: throw IllegalStateException("cannot open")
                pfd = d
                Media(lib, d.fileDescriptor)
            } else {
                Media(lib, uri)
            }
            media.setHWDecoderEnabled(true, false)
            p.media = media
            media.release()
            p.play()
            p.rate = speed
        } catch (_: Throwable) {
            buffering = false
            error = "Could not open this file."
        }
    }

    private fun seekBy(deltaMs: Long) {
        val p = vlc ?: return
        p.time = (p.time + deltaMs).coerceIn(0L, if (lenMs > 0) lenMs else Long.MAX_VALUE)
    }

    private fun saveProgress() {
        val id = ids.getOrElse(index) { -1L }
        val p = vlc ?: return
        if (id >= 0 && lenMs > 0) PlayerHub.store.setVideoPosition(id, if (p.time > lenMs - 5_000) 0L else p.time)
    }

    private fun markFinished() {
        val id = ids.getOrElse(index) { -1L }
        if (id >= 0) {
            PlayerHub.store.setVideoPosition(id, 0L)
            PlayerHub.store.markWatched(id)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        var controls by remember { mutableStateOf(true) }
        var touched by remember { mutableIntStateOf(0) }
        var dragging by remember { mutableStateOf<Float?>(null) }
        var audioMenu by remember { mutableStateOf(false) }
        var subMenu by remember { mutableStateOf(false) }
        var speedMenu by remember { mutableStateOf(false) }
        LaunchedEffect(controls, playing, touched, audioMenu, subMenu, speedMenu) {
            if (controls && playing && !audioMenu && !subMenu && !speedMenu) {
                delay(4000)
                controls = false
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    VLCVideoLayout(ctx).also { layout ->
                        vlc?.attachViews(layout, null, true, false)
                        open(index)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controls = !controls; touched++ },
                        onDoubleTap = { at -> seekBy(if (at.x < size.width / 2f) -10_000L else 10_000L); touched++ },
                    )
                },
            )
            if (buffering && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            error?.let {
                Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp), fontSize = 18.sp)
            }
            if (controls) {
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { finish() }) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Text(title, color = Color.White, fontSize = 16.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { audioMenu = true }) { Icon(Icons.Rounded.Audiotrack, "Audio track", tint = Color.White) }
                        DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false }) {
                            if (audioTracks.isEmpty()) DropdownMenuItem(text = { Text("No audio tracks") }, onClick = { audioMenu = false })
                            audioTracks.forEach { (id, name) ->
                                DropdownMenuItem(
                                    text = { Text((if (id == audioSel) "• " else "") + name) },
                                    onClick = { vlc?.audioTrack = id; audioSel = id; audioMenu = false },
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { subMenu = true }) { Icon(Icons.Rounded.Subtitles, "Subtitles", tint = Color.White) }
                        DropdownMenu(expanded = subMenu, onDismissRequest = { subMenu = false }) {
                            if (subTracks.isEmpty()) DropdownMenuItem(text = { Text("No subtitles") }, onClick = { subMenu = false })
                            subTracks.forEach { (id, name) ->
                                DropdownMenuItem(
                                    text = { Text((if (id == subSel) "• " else "") + name) },
                                    onClick = { vlc?.spuTrack = id; subSel = id; subMenu = false },
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { speedMenu = true }) { Icon(Icons.Rounded.Speed, "Speed", tint = Color.White) }
                        DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                                DropdownMenuItem(
                                    text = { Text((if (s == speed) "• " else "") + "${s}x") },
                                    onClick = { speed = s; vlc?.rate = s; speedMenu = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = {
                        scaleIdx = (scaleIdx + 1) % scales.size
                        vlc?.videoScale = scales[scaleIdx].second
                    }) { Icon(Icons.Rounded.AspectRatio, "Picture size: ${scales[scaleIdx].first}", tint = Color.White) }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(clock(dragging?.let { (it * lenMs).toLong() } ?: posMs), color = Color.White, fontSize = 13.sp)
                        ThinSlider(
                            value = dragging ?: if (lenMs > 0) (posMs.toFloat() / lenMs).coerceIn(0f, 1f) else 0f,
                            onValueChange = { dragging = it; touched++ },
                            onValueChangeFinished = {
                                dragging?.let { vlc?.time = (it * lenMs).toLong() }
                                dragging = null
                            },
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        Text(clock(lenMs), color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (index > 0) open(index - 1) else vlc?.time = 0L }) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = { if (playing) vlc?.pause() else vlc?.play() }) {
                            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(44.dp))
                        }
                        IconButton(onClick = { if (index < uris.lastIndex) open(index + 1) }, enabled = index < uris.lastIndex) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
        }
    }

    private fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    override fun onPause() {
        super.onPause()
        vlc?.pause()
        saveProgress()
    }

    override fun onDestroy() {
        try {
            saveProgress()
            vlc?.stop()
            vlc?.detachViews()
            vlc?.release()
            libVlc?.release()
            pfd?.close()
        } catch (_: Throwable) {
        }
        vlc = null
        libVlc = null
        super.onDestroy()
    }
}
