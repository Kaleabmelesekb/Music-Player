package dev.sonara.player.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.padding(start = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        Group("Look") {
            Label("Theme")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Dark", 3 to "AMOLED", 2 to "Light", 0 to "System").forEach { (mode, name) ->
                    FilterChip(selected = s.themeMode == mode, onClick = { vm.updateSettings { it.copy(themeMode = mode) } }, label = { Text(name) })
                }
            }
            Label("Accent colour")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Accents.forEach { c ->
                    val chosen = s.accent == c
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(if (chosen) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { vm.updateSettings { it.copy(accent = c) } },
                        contentAlignment = Alignment.Center,
                    ) { if (chosen) Icon(Icons.Rounded.Check, null, tint = Color.Black.copy(alpha = 0.7f), modifier = Modifier.size(18.dp)) }
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                SwitchRow("Material You", "Use the colours of your wallpaper instead of an accent.", s.dynamicColor) { v -> vm.updateSettings { it.copy(dynamicColor = v) } }
            }
            Spacer(Modifier.height(6.dp))
            SwitchRow("Colours from the cover", "Tint the player and the whole app with the playing song's artwork.", s.albumColors) { v -> vm.updateSettings { it.copy(albumColors = v) } }
        }

        Group("Appearance") { AppearanceSettings() }

        Group("Library") {
            Label("Hide tracks shorter than")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 15 to "15 s", 30 to "30 s", 60 to "1 min").forEach { (sec, name) ->
                    FilterChip(selected = s.minDurationSec == sec, onClick = { vm.setMinDuration(sec) }, label = { Text(name) })
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.refresh() }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Rescan library", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${songs.size} songs · ${albums.size} albums · ${artists.size} artists",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Rounded.Refresh, null, tint = MaterialTheme.colorScheme.primary)
            }
        }

        Group("Player") {
            SwitchRow("Keep screen on", "While Now Playing is open.", s.keepScreenOn) { v -> vm.updateSettings { it.copy(keepScreenOn = v) } }
            BounceControl(vm)
            SwitchRow("Spectrum on Now Playing", "Needs microphone permission, Android requires it for audio visuals.", s.showVisualizer) { v ->
                vm.updateSettings { it.copy(showVisualizer = v) }
            }
        }

        Group("Video engine") {
            var engine by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(dev.sonara.player.VlcSupport.mode()) }
            ChipsRow(listOf(0 to "Automatic", 1 to "Built-in only", 2 to "VLC always"), engine) { engine = it; dev.sonara.player.VlcSupport.setMode(it) }
            Text(
                "Automatic uses the built-in player and switches to the VLC engine when a file can't be read or has no usable picture. The VLC engine has simpler controls.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        Group("Sound") {
            Row(
                Modifier.fillMaxWidth().clickable { vm.go(dev.sonara.player.Route.Equalizer) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Studio equalizer and reverb", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "10 precise bands and room reverb with size, decay, pre-delay and more.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SwitchRow("Skip silence", "Jumps over silent stretches, handy for podcasts and live recordings.", s.skipSilence) { v ->
                vm.updateSettings { it.copy(skipSilence = v) }
            }
            Label("Fade between songs")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 3 to "3 s", 6 to "6 s", 10 to "10 s").forEach { (sec, name) ->
                    FilterChip(selected = s.crossfadeSec == sec, onClick = { vm.updateSettings { it.copy(crossfadeSec = sec) } }, label = { Text(name) })
                }
            }
            Spacer(Modifier.height(6.dp))
            SwitchRow("Smooth play and pause", "A short fade instead of an abrupt cut.", s.smoothPause) { v ->
                vm.updateSettings { it.copy(smoothPause = v) }
            }
            SwitchRow("Remember long tracks", "Audiobooks, podcasts and mixes over 15 minutes resume where you stopped.", s.resumeLong) { v ->
                vm.updateSettings { it.copy(resumeLong = v) }
            }
        }

        Group("Privacy") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.go(dev.sonara.player.Route.Vault) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Private vault", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Hide songs, videos and folders behind a PIN.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
            }
        }

        Group("Video") {
            Label("Double-tap skip")
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { sec ->
                    FilterChip(selected = s.seekStepSec == sec, onClick = { vm.updateSettings { it.copy(seekStepSec = sec) } }, label = { Text("$sec s") })
                }
            }
            Spacer(Modifier.height(6.dp))
            SwitchRow("Keep playing the sound", "Leaving a video keeps its audio going, with controls in the notification.", s.bgVideo) { v ->
                vm.updateSettings { it.copy(bgVideo = v) }
            }
            SwitchRow("Picture-in-picture on leaving", "A video keeps playing in a small window when you go home.", s.autoPip) { v ->
                vm.updateSettings { it.copy(autoPip = v) }
            }
        }

        Group("About") {
            Text(
                "Sonara 1.0\nA local-first music and video player. Your library and lists stay on this phone. The only thing that ever goes online is the lyrics lookup, and only when you tap it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        content()
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** How hard the cover bounces to the bass. Lives in Settings and on the sound page. */
@Composable
fun BounceControl(vm: MusicViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            if (s.bounce == 0) "Beat bounce  off" else "Beat bounce  ${s.bounce}%",
            style = MaterialTheme.typography.bodyLarge,
        )
        ThinSlider(value = s.bounce / 100f, onValueChange = { v -> vm.updateSettings { it.copy(bounce = (v * 100).roundToInt()) } })
        Text(
            "The cover on Now Playing swells with the kick and low bass. Needs the microphone permission, because Android only lets apps read the sound that way.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Your own picture behind the app, and the finer touches: text size, font, corners, cover shape. */
@Composable
private fun AppearanceSettings() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            if (!Look.setPicture(ctx, uri)) android.widget.Toast.makeText(ctx, "Could not use that picture", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable { pick.launch("image/*") }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (Look.hasPicture) "Change background picture" else "Background picture", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Choose any picture from your phone to sit behind the whole app.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (Look.hasPicture) TextButton(onClick = { Look.clearPicture(ctx) }) { Text("Remove") }
    }
    if (Look.hasPicture) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                if (android.os.Build.VERSION.SDK_INT >= 31) "Blur  ${Look.blur.v}" else "Blur  (needs Android 12 or newer)",
                style = MaterialTheme.typography.bodyLarge,
            )
            ThinSlider(
                value = Look.blur.v / 30f, onValueChange = { Look.blur.v = (it * 30).roundToInt() },
                enabled = android.os.Build.VERSION.SDK_INT >= 31,
            )
            Text("Darken  ${Look.dim.v}%", style = MaterialTheme.typography.bodyLarge)
            ThinSlider(value = Look.dim.v / 90f, onValueChange = { Look.dim.v = (it * 90).roundToInt() })
        }
        SwitchRow("Accent from the picture", "Colour buttons and highlights to match it. Overrides the accent above.", Look.accentFromPicture.v) { Look.accentFromPicture.v = it }
    }
    Label("Text size")
    ChipsRow(listOf(90 to "Small", 100 to "Normal", 115 to "Large", 130 to "Huge"), Look.textScale.v) { Look.textScale.v = it }
    Label("Font")
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(SubFonts.names) { i, name ->
            FilterChip(
                selected = Look.font.v == i, onClick = { Look.font.v = i },
                label = { Text(name, fontFamily = SubFonts.family(i)) },
            )
        }
    }
    Label("Corners")
    ChipsRow(listOf(0 to "Sharp", 1 to "Normal", 2 to "Round", 3 to "Pill"), Look.corners.v) { Look.corners.v = it }
    Label("Cover on Now Playing")
    ChipsRow(listOf(0 to "Rounded", 3 to "Soft", 1 to "Circle", 2 to "Square"), Look.coverShape.v) { Look.coverShape.v = it }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun ChipsRow(items: List<Pair<Int, String>>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (v, name) -> FilterChip(selected = selected == v, onClick = { onPick(v) }, label = { Text(name) }) }
    }
}
