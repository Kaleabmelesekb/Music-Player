package dev.sonara.player.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import dev.sonara.player.MusicViewModel
import dev.sonara.player.Route
import dev.sonara.player.data.Lrc
import dev.sonara.player.player.ArtLoader
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.player.VisualizerHub

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val song = vm.song(ui.currentId)
    val position by rememberPlayerPosition(ui)
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsFull by remember { mutableStateOf(false) }
    if (!showLyrics && lyricsFull) lyricsFull = false
    androidx.activity.compose.BackHandler(enabled = lyricsFull) { lyricsFull = false }
    val screenView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(lyricsFull) {
        val before = screenView.keepScreenOn
        if (lyricsFull) screenView.keepScreenOn = true
        onDispose { if (lyricsFull) screenView.keepScreenOn = before }
    }

    val accent = Color(settings.accent)
    val palette = rememberArtPalette(ui.currentId, ui.albumId, settings.albumColors && !ui.isVideo)

    // Spectrum needs the microphone permission because Android guards the Visualizer with it.
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var wantSpectrum by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micGranted = ok
        if (ok && wantSpectrum) vm.updateSettings { it.copy(showVisualizer = true) }
    }
    val spectrumOn = settings.showVisualizer && micGranted
    val bounceOn = settings.bounce > 0
    LaunchedEffect(spectrumOn, ui.audioSession) {
        if (spectrumOn && ui.audioSession > 0) PlayerHub.visualizer.start(ui.audioSession) else PlayerHub.visualizer.stop()
    }
    // The cover pops on each kick: a quick swell, then a smooth fall back. Nothing moves between hits.
    val bassEnv = remember { Animatable(0f) }
    val popScope = rememberCoroutineScope()
    DisposableEffect(bounceOn) {
        PlayerHub.beatTapOn(bounceOn)
        onDispose { PlayerHub.beatTapOn(false) }
    }
    LaunchedEffect(bounceOn) {
        if (!bounceOn) {
            bassEnv.animateTo(0f)
            return@LaunchedEffect
        }
        var pop: kotlinx.coroutines.Job? = null
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            val beat = dev.sonara.player.player.BeatTap.poll() ?: continue
            pop?.cancel()
            pop = popScope.launch {
                bassEnv.animateTo(beat.strength, tween(45, easing = LinearOutSlowInEasing))
                bassEnv.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            }
        }
    }

    val ink = Color(0xFF121212)
    val soft = ink.copy(alpha = 0.55f)
    var menu by remember { mutableStateOf(false) }
    val hasLyrics = vm.lyrics(ui.currentId) != null
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
        Box(modifier.fillMaxSize()) {
            SoftBackdrop(palette, accent, dark = false, amoled = false, modifier = Modifier.fillMaxSize())
            val lyricsPane: @Composable () -> Unit = {
                LyricsArea(vm, ui.currentId, position, lyricsFull, onToggleFull = { lyricsFull = !lyricsFull }, onClose = { showLyrics = false })
            }
            val artPane: @Composable (Modifier) -> Unit = { m ->
                ArtPane(ui.currentId, ui.albumId, ui.album, ui.isPlaying, bassEnv, settings.bounce / 100f, m, onTap = { showLyrics = true }) { vm.toggleFavorite(ui.currentId) }
            }
            val topBar: @Composable () -> Unit = {
                if (!lyricsFull) {
                    // top bar: back, where it is playing from, and the menu
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.nowPlayingOpen = false }) { Icon(Icons.Rounded.KeyboardArrowDown, "Close", Modifier.size(26.dp)) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PLAYING FROM", fontSize = 10.sp, letterSpacing = 1.6.sp, color = soft)
                            Text(ui.source.ifBlank { "Your library" }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", Modifier.size(22.dp)) }
                            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Song options") }, enabled = song != null,
                                    onClick = { menu = false; song?.let { vm.actionSong = it } },
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(if (hasLyrics) "Lyrics" else "Find lyrics") },
                                    onClick = { menu = false; showLyrics = true },
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        val on = ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack
                                        Text(if (on) "Sleep timer · on" else "Sleep timer")
                                    },
                                    onClick = { menu = false; vm.sleepOpen = true },
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Speed · ${"%.2f".format(ui.speed).trimEnd('0').trimEnd('.')}x") },
                                    onClick = {
                                        val steps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                                        val next = steps.firstOrNull { it > ui.speed + 0.01f } ?: steps.first()
                                        PlayerHub.setSpeedPitch(next, ui.pitch)
                                    },
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("8D, effects and equalizer") },
                                    onClick = { menu = false; vm.nowPlayingOpen = false; vm.go(Route.Equalizer) },
                                )
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(if (spectrumOn) "Hide spectrum" else "Show spectrum") },
                                    onClick = {
                                        menu = false
                                        if (spectrumOn) {
                                            vm.updateSettings { it.copy(showVisualizer = false) }
                                        } else if (micGranted) {
                                            vm.updateSettings { it.copy(showVisualizer = true) }
                                        } else {
                                            wantSpectrum = true
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

            }
            val controls: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                if (!lyricsFull) {
                  // With the cover up top, the title, the seek bar and the buttons share what is left evenly.
                  Column(
                    if (showLyrics) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = if (showLyrics) Arrangement.spacedBy(14.dp) else Arrangement.SpaceEvenly,
                  ) {
                    if (spectrumOn) {
                        Spectrum(Modifier.fillMaxWidth().height(32.dp), ink)
                    }

                    // heart, name and artist, queue
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val fav = ui.currentId in favs
                        IconButton(onClick = { vm.toggleFavorite(ui.currentId) }, enabled = ui.currentId >= 0) {
                            Icon(
                                if (fav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, "Favorite",
                                tint = if (fav) accent else ink, modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                ui.title.ifBlank { "Nothing playing" }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                if (hasLyrics) {
                                    Text(
                                        "LYRICS", fontSize = 8.sp, color = soft, letterSpacing = 0.3.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .border(1.dp, soft, RoundedCornerShape(9.dp))
                                            .clickable { showLyrics = !showLyrics }
                                            .padding(horizontal = 5.dp, vertical = 0.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    ui.artist, fontSize = 13.sp, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).clickable(enabled = song != null) {
                                        vm.nowPlayingOpen = false
                                        vm.go(Route.ArtistPage(ui.artist))
                                    },
                                )
                            }
                        }
                        IconButton(onClick = { vm.queueOpen = true }) { Icon(Icons.Rounded.QueueMusic, "Queue", Modifier.size(22.dp)) }
                    }

                    Box(Modifier.padding(horizontal = 7.dp)) { SeekBar(ui.durationMs, position, ink) }

                    // repeat, previous, play, next, shuffle
                    Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { PlayerHub.cycleRepeat() }) {
                            Icon(
                                if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat",
                                tint = if (ui.repeat == Player.REPEAT_MODE_OFF) soft else ink, modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(onClick = { PlayerHub.previous() }, Modifier.size(48.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(30.dp)) }
                        Box(
                            Modifier.size(56.dp).clip(CircleShape).background(ink).clickable { PlayerHub.toggle() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (ui.buffering) CircularProgressIndicator(Modifier.size(46.dp), color = Color.White.copy(alpha = 0.4f), strokeWidth = 2.dp)
                            Icon(
                                if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (ui.isPlaying) "Pause" else "Play", Modifier.size(30.dp), tint = Color.White,
                            )
                        }
                        IconButton(onClick = { PlayerHub.next() }, Modifier.size(48.dp)) { Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(30.dp)) }
                        IconButton(onClick = { PlayerHub.toggleShuffle() }) {
                            Icon(Icons.Rounded.Shuffle, "Shuffle", Modifier.size(22.dp), tint = if (ui.shuffle) ink else soft)
                        }
                    }
                  }
                }
            }
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            // A tablet, or a phone turned on its side: the cover on the left, everything else on the right.
            val twoPane = cfg.screenWidthDp >= 560 && cfg.screenWidthDp > cfg.screenHeightDp * 1.15f && !lyricsFull
            if (twoPane) {
                Row(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp), contentAlignment = Alignment.Center,
                    ) {
                        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
                        Crossfade(showLyrics, label = "lyrics", animationSpec = tween(250)) { lyricsMode ->
                            if (lyricsMode) lyricsPane() else artPane(Modifier.size(side * 0.94f))
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        topBar()
                        Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = 560.dp)) { controls() }
                    }
                }
            } else
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                topBar()

                // the cover, or the lyrics in its place
                Box(
                    if (showLyrics) Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp) else Modifier.fillMaxWidth().padding(top = 8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(showLyrics, label = "lyrics", animationSpec = tween(250)) { lyricsMode ->
                        if (lyricsMode) lyricsPane() else artPane(Modifier.fillMaxWidth().aspectRatio(1f))
                    }
                }


                if (!lyricsFull) {
                    controls()
                    Spacer(Modifier.height(30.dp))
                }
            }
        }
    }
}

/** Big cover that breathes while playing; swipe it sideways to change song. */
@Composable
private fun ArtPane(songId: Long, albumId: Long, album: String, playing: Boolean, bass: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, amount: Float, size: Modifier, onTap: () -> Unit, onDoubleTap: () -> Unit) {
    val scale by animateFloatAsState(if (playing) 1f else 0.88f, spring(dampingRatio = 0.6f, stiffness = 200f), label = "scale")
    var drag by remember { mutableFloatStateOf(0f) }
    val coverShape: androidx.compose.ui.graphics.Shape = when (Look.coverShape.v) {
        1 -> androidx.compose.foundation.shape.CircleShape
        2 -> androidx.compose.ui.graphics.RectangleShape
        3 -> RoundedCornerShape(28.dp)
        else -> RoundedCornerShape(8.dp)
    }
    Box(
        size
            .graphicsLayer {
                val s = scale * (1f + bass.value * amount * 0.16f)
                scaleX = s
                scaleY = s
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { onDoubleTap() }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onHorizontalDrag = { _, d -> drag += d },
                    onDragEnd = {
                        if (drag < -120f) PlayerHub.next() else if (drag > 120f) PlayerHub.previous()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                )
            }
            .shadow(10.dp, coverShape),
    ) {
        Artwork(songId, albumId, Modifier.fillMaxSize(), size = 900, shape = coverShape, seed = album)
    }
}

@Composable
private fun SeekBar(durationMs: Long, positionMs: Long, ink: Color) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val dur = durationMs.coerceAtLeast(1L)
    val shown = if (dragging) dragValue else (positionMs.toFloat() / dur).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        ThinSeekBar(
            fraction = shown,
            onChange = { dragging = true; dragValue = it },
            onDone = {
                PlayerHub.seekTo((dragValue * dur).toLong())
                dragging = false
            },
            color = ink,
            trackColor = ink.copy(alpha = 0.18f),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtTime(if (dragging) (dragValue * dur).toLong() else positionMs), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.6f))
            Text(fmtTime(durationMs), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun Spectrum(modifier: Modifier, color: Color) {
    val bars by PlayerHub.visualizer.bars.collectAsStateWithLifecycle()
    Canvas(modifier) {
        val n = VisualizerHub.BARS
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val v = bars.getOrElse(i) { 0f }.coerceIn(0f, 1f)
            val h = (size.height * v).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color.copy(alpha = 0.45f + 0.55f * v),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}

@Composable
private fun LyricsPane(vm: MusicViewModel, songId: Long, positionMs: Long, scale: Float, family: androidx.compose.ui.text.font.FontFamily, onFind: () -> Unit) {
    val text = vm.lyrics(songId)
    val song = vm.song(songId)
    when {
        text == null -> Column(
            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Lyrics, null, Modifier.size(44.dp), tint = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))
            Text("No lyrics yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Paste them in once and they stay with the song.", style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.6f), textAlign = TextAlign.Center,
            )
            if (song != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onFind) { Text("Find online") }
                    TextButton(onClick = { vm.lyricsEditSong = song }) { Text("Paste") }
                }
            }
        }
        Lrc.isSynced(text) -> {
            val lines = remember(text) { Lrc.parse(text) }
            val active = Lrc.activeIndex(lines, positionMs)
            val state = rememberLazyListState()
            LaunchedEffect(active) { if (active >= 0) state.animateScrollToItem((active - 2).coerceAtLeast(0)) }
            LazyColumn(state = state, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                itemsIndexed(lines) { i, line ->
                    val current = i == active
                    Text(
                        line.text.ifBlank { "♪" },
                        fontSize = (if (current) 24 else 20).times(scale).sp,
                        fontFamily = family,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (current) 1f else 0.45f)
                            .clickable { PlayerHub.seekTo(line.timeMs) }
                            .padding(vertical = 10.dp),
                    )
                }
            }
        }
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text, fontSize = (19 * scale).sp, lineHeight = (29 * scale).sp, fontFamily = family, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

/** Lyrics where the cover was, with the small row of controls under them. Tap the cover to get here, the cross to leave. */
@Composable
private fun LyricsArea(vm: MusicViewModel, songId: Long, positionMs: Long, full: Boolean, onToggleFull: () -> Unit, onClose: () -> Unit) {
    val song = vm.song(songId)
    // Size and place are kept as they were left. Pinch the lyrics with two fingers to resize them, drag with two to move them.
    var zoom by remember { mutableFloatStateOf(PlayerHub.store.getFloat("lyr_zoom", 1f).coerceIn(0.6f, 2.6f)) }
    var lift by remember { mutableFloatStateOf(PlayerHub.store.getFloat("lyr_lift", 0f)) }
    var font by remember { mutableIntStateOf(PlayerHub.store.getInt("lyr_font", 0)) }
    var searching by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(PlayerHub.store.getInt("lyr_opts", 1) == 1) }
    val family = remember(font) { SubFonts.family(font) }
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                val z = event.calculateZoom()
                                val p = event.calculatePan()
                                if (z != 1f) zoom = (zoom * z).coerceIn(0.6f, 2.6f)
                                if (p.y != 0f) lift = (lift + p.y).coerceIn(-size.height * 0.45f, size.height * 0.45f)
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        PlayerHub.store.putFloat("lyr_zoom", zoom)
                        PlayerHub.store.putFloat("lyr_lift", lift)
                    }
                },
        ) {
            Box(Modifier.fillMaxSize().offset { androidx.compose.ui.unit.IntOffset(0, lift.roundToInt()) }) {
                LyricsPane(vm, songId, positionMs, zoom, family) { searching = true }
            }
        }
        if (showOptions) Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricButton("Close lyrics", onClose) { Icon(Icons.Rounded.Close, null, Modifier.size(20.dp)) }
            Box {
                LyricButton("Text size and font", { styleMenu = true }) { Icon(Icons.Rounded.FormatSize, null, Modifier.size(20.dp)) }
                androidx.compose.material3.DropdownMenu(expanded = styleMenu, onDismissRequest = { styleMenu = false }) {
                    Text(
                        "Size ${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { zoom = (zoom - 0.1f).coerceAtLeast(0.6f); PlayerHub.store.putFloat("lyr_zoom", zoom) }) { Text("A−") }
                        TextButton(onClick = { zoom = (zoom + 0.1f).coerceAtMost(2.6f); PlayerHub.store.putFloat("lyr_zoom", zoom) }) { Text("A+") }
                        TextButton(onClick = {
                            zoom = 1f; lift = 0f
                            PlayerHub.store.putFloat("lyr_zoom", zoom); PlayerHub.store.putFloat("lyr_lift", lift)
                        }) { Text("Reset") }
                    }
                    Text(
                        "Two fingers on the lyrics: pinch to resize, drag to move.", style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 220.dp),
                    )
                    SubFonts.names.forEachIndexed { i, name ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(name, fontFamily = SubFonts.family(i), color = if (i == font) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current) },
                            onClick = { font = i; PlayerHub.store.putInt("lyr_font", i); styleMenu = false },
                        )
                    }
                }
            }
            if (song != null) {
                LyricButton("Edit lyrics", { vm.lyricsEditSong = song }) { Text("Edit", fontSize = 14.sp) }
                LyricButton("Search for lyrics", { searching = true }) { Text("Search", fontSize = 14.sp) }
            }
            LyricButton(if (full) "Exit full screen" else "Full screen", onToggleFull) {
                Icon(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, null, Modifier.size(20.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (showOptions) "Hide lyric buttons" else "Show lyric buttons") {
                showOptions = !showOptions
                PlayerHub.store.putInt("lyr_opts", if (showOptions) 1 else 0)
            }.padding(vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (showOptions) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp, null, Modifier.size(22.dp))
        }
    }
    if (searching && song != null) {
        LyricsSearchDialog(song, onPick = { text -> vm.saveLyrics(song.id, text); searching = false }, onClose = { searching = false })
    }
}

@Composable
private fun LyricButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
