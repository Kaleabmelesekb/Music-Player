package dev.sonara.player.ui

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

    // Colours lifted from the cover; they fade into each other when the song changes.
    val extracted by produceState<Pair<Int, Int>?>(null, ui.currentId, ui.albumId, settings.albumColors) {
        value = null
        if (!settings.albumColors) return@produceState
        val bmp = ArtLoader.cached(ui.currentId, ui.albumId, 256) ?: ArtLoader.load(ctx, ui.currentId, ui.albumId, 256)
        if (bmp != null) value = ArtLoader.colors(bmp)
    }
    val accent = Color(settings.accent)
    val base = Color(0xFF0B0B12)
    val top by animateColorAsState(
        extracted?.first?.let { Color(it).copy(alpha = 0.85f).compositeOver(base) }
            ?: accent.copy(alpha = 0.45f).compositeOver(base),
        tween(700), label = "top",
    )
    val mid by animateColorAsState(
        extracted?.second?.let { Color(it).copy(alpha = 0.6f).compositeOver(base) }
            ?: accent.copy(alpha = 0.2f).compositeOver(base),
        tween(700), label = "mid",
    )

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
    val bounceOn = settings.bounce > 0 && micGranted
    // The beat bounce listens to the same audio tap as the spectrum, so it asks for the microphone once.
    LaunchedEffect(Unit) {
        if (settings.bounce > 0 && !micGranted && !PlayerHub.store.getBool("mic_asked", false)) {
            PlayerHub.store.putBool("mic_asked", true)
            wantSpectrum = false
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(spectrumOn || bounceOn, ui.audioSession) {
        if ((spectrumOn || bounceOn) && ui.audioSession > 0) PlayerHub.visualizer.start(ui.audioSession) else PlayerHub.visualizer.stop()
    }
    // The cover pops on each kick: a quick swell, then a smooth fall back. Nothing moves between hits.
    val bassEnv = remember { Animatable(0f) }
    LaunchedEffect(bounceOn) {
        if (bounceOn) {
            PlayerHub.visualizer.kicks.collectLatest { strength ->
                bassEnv.animateTo(strength, tween(55, easing = LinearOutSlowInEasing))
                bassEnv.animateTo(0f, tween(340, easing = FastOutSlowInEasing))
            }
        } else {
            bassEnv.animateTo(0f)
        }
    }

    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
        Box(
            modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(top, mid, base))),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // top bar
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.nowPlayingOpen = false }) { Icon(Icons.Rounded.KeyboardArrowDown, "Close", Modifier.size(32.dp)) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PLAYING FROM", fontSize = 10.sp, letterSpacing = 1.6.sp, color = Color.White.copy(alpha = 0.6f))
                        Text(
                            ui.source.ifBlank { "Your library" }, style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { song?.let { vm.actionSong = it } }, enabled = song != null) { Icon(Icons.Rounded.MoreVert, "More") }
                }

                // art or lyrics
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Crossfade(showLyrics, label = "lyrics", animationSpec = tween(250)) { lyricsMode ->
                        if (lyricsMode) {
                            LyricsPane(vm, ui.currentId, position)
                        } else {
                            ArtPane(ui.currentId, ui.albumId, ui.album, ui.isPlaying, bassEnv, settings.bounce / 100f) { vm.toggleFavorite(ui.currentId) }
                        }
                    }
                }

                if (spectrumOn) {
                    Spectrum(Modifier.fillMaxWidth().height(36.dp), accent)
                    Spacer(Modifier.height(8.dp))
                }

                // title row
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            ui.title.ifBlank { "Nothing playing" }, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            ui.artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(enabled = song != null) {
                                vm.nowPlayingOpen = false
                                vm.go(Route.ArtistPage(ui.artist))
                            },
                        )
                    }
                    val fav = ui.currentId in favs
                    IconButton(onClick = { vm.toggleFavorite(ui.currentId) }, enabled = ui.currentId >= 0) {
                        Icon(
                            if (fav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, "Favorite",
                            tint = if (fav) accent else Color.White, modifier = Modifier.size(28.dp),
                        )
                    }
                }

                SeekBar(ui.durationMs, position, accent)

                // transport
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { PlayerHub.toggleShuffle() }) {
                        Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (ui.shuffle) accent else Color.White.copy(alpha = 0.7f))
                    }
                    IconButton(onClick = { PlayerHub.previous() }, Modifier.size(60.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(40.dp))
                    }
                    Box(
                        Modifier
                            .size(76.dp)
                            .shadow(18.dp, CircleShape, ambientColor = accent, spotColor = accent)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { PlayerHub.toggle() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (ui.buffering) CircularProgressIndicator(Modifier.size(64.dp), color = Color(0xFF14101A).copy(alpha = 0.35f), strokeWidth = 3.dp)
                        Icon(
                            if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (ui.isPlaying) "Pause" else "Play", Modifier.size(42.dp), tint = Color(0xFF14101A),
                        )
                    }
                    IconButton(onClick = { PlayerHub.next() }, Modifier.size(60.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(40.dp))
                    }
                    IconButton(onClick = { PlayerHub.cycleRepeat() }) {
                        Icon(
                            if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat",
                            tint = if (ui.repeat == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.7f) else accent,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // action row
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(Icons.Rounded.Lyrics, "Lyrics", tint = if (showLyrics) accent else Color.White.copy(alpha = 0.8f))
                    }
                    // One tap steps through the usual speeds, since hiding this in a menu is what people dislike in other players.
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                val steps = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
                                val next = steps.firstOrNull { it > ui.speed + 0.01f } ?: steps.first()
                                PlayerHub.setSpeedPitch(next, ui.pitch)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${"%.2f".format(ui.speed).trimEnd('0').trimEnd('.')}x", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = if (kotlin.math.abs(ui.speed - 1f) > 0.01f) accent else Color.White.copy(alpha = 0.8f),
                        )
                    }
                    IconButton(onClick = { vm.sleepOpen = true }) {
                        val on = ui.sleepRemainingMs > 0 || ui.sleepEndOfTrack
                        Icon(Icons.Rounded.Timer, "Sleep timer", tint = if (on) accent else Color.White.copy(alpha = 0.8f))
                    }
                    IconButton(onClick = {
                        if (spectrumOn) {
                            vm.updateSettings { it.copy(showVisualizer = false) }
                        } else if (micGranted) {
                            vm.updateSettings { it.copy(showVisualizer = true) }
                        } else {
                            wantSpectrum = true
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }) {
                        Icon(Icons.Rounded.GraphicEq, "Spectrum", tint = if (spectrumOn) accent else Color.White.copy(alpha = 0.8f))
                    }
                    IconButton(onClick = { vm.nowPlayingOpen = false; vm.go(Route.Equalizer) }) {
                        Icon(Icons.Rounded.Tune, "Equalizer", tint = Color.White.copy(alpha = 0.8f))
                    }
                    IconButton(onClick = { vm.queueOpen = true }) {
                        Icon(Icons.Rounded.QueueMusic, "Queue", tint = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        }
    }
}

/** Big cover that breathes while playing; swipe it sideways to change song. */
@Composable
private fun ArtPane(songId: Long, albumId: Long, album: String, playing: Boolean, bass: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, amount: Float, onDoubleTap: () -> Unit) {
    val scale by animateFloatAsState(if (playing) 1f else 0.88f, spring(dampingRatio = 0.6f, stiffness = 200f), label = "scale")
    var drag by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                val s = scale * (1f + bass.value * amount * 0.16f)
                scaleX = s
                scaleY = s
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onDoubleTap() }) }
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
            .shadow(28.dp, RoundedCornerShape(32.dp)),
    ) {
        Artwork(songId, albumId, Modifier.fillMaxSize(), size = 900, shape = RoundedCornerShape(32.dp), seed = album)
    }
}

@Composable
private fun SeekBar(durationMs: Long, positionMs: Long, accent: Color) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val dur = durationMs.coerceAtLeast(1L)
    val shown = if (dragging) dragValue else (positionMs.toFloat() / dur).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        FlatSeekBar(
            fraction = shown,
            onChange = { dragging = true; dragValue = it },
            onDone = {
                PlayerHub.seekTo((dragValue * dur).toLong())
                dragging = false
            },
            color = accent,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtTime(if (dragging) (dragValue * dur).toLong() else positionMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            Text(fmtTime(durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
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
private fun LyricsPane(vm: MusicViewModel, songId: Long, positionMs: Long) {
    val text = vm.lyrics(songId)
    val song = vm.song(songId)
    when {
        text == null -> Column(
            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Lyrics, null, Modifier.size(44.dp), tint = Color.White.copy(alpha = 0.5f))
            Spacer(Modifier.height(10.dp))
            Text("No lyrics yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Paste them in once and they stay with the song.", style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center,
            )
            if (song != null) TextButton(onClick = { vm.lyricsEditSong = song }) { Text("Add or find lyrics") }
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
                        fontSize = if (current) 24.sp else 20.sp,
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
                text, fontSize = 19.sp, lineHeight = 29.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}
