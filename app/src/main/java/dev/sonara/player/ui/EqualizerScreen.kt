package dev.sonara.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sonara.player.MusicViewModel
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.player.SoundFx
import dev.sonara.player.player.Studio
import dev.sonara.player.player.StudioDsp
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val eq by PlayerHub.effects.state.collectAsStateWithLifecycle()
    val ui by PlayerHub.ui.collectAsStateWithLifecycle()
    val fx = PlayerHub.effects

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Text("Sound", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { fx.reset(); PlayerHub.pickFx(SoundFx.OFF) }) { Text("Reset") }
        }

        EffectsCard()
        Spacer(Modifier.height(14.dp))
        StudioEqCard()
        Spacer(Modifier.height(14.dp))
        StudioReverbCard()
        Spacer(Modifier.height(14.dp))

        if (!eq.available) {
            EmptyState(
                Icons.Rounded.GraphicEq, "Equalizer not ready",
                "Start a song first. The equalizer attaches to the player once something is playing.",
            )
        } else {
            Card(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Equalizer", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (eq.enabled) "On" else "Off", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = eq.enabled, onCheckedChange = { fx.setEnabled(it) })
                    }
                    if (eq.presets.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                            itemsIndexed(eq.presets) { i, name ->
                                FilterChip(selected = eq.preset == i, onClick = { fx.usePreset(i) }, label = { Text(name) })
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().height(220.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        eq.freqsHz.forEachIndexed { i, hz ->
                            BandSlider(
                                level = eq.levels.getOrElse(i) { 0 },
                                min = eq.minLevel, max = eq.maxLevel,
                                label = if (hz >= 1000) "${hz / 1000}k".replace(".0", "") else "$hz",
                                enabled = eq.enabled,
                                onChange = { fx.setBand(i, it) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Card(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Effects", style = MaterialTheme.typography.titleMedium)
                    EffectSlider("Bass boost", eq.bass / 10f, 0f..100f, eq.bassSupported, "%d%%") { fx.setBass((it * 10).roundToInt()) }
                    EffectSlider("Virtualizer", eq.virt / 10f, 0f..100f, eq.virtSupported, "%d%%") { fx.setVirtualizer((it * 10).roundToInt()) }
                    EffectSlider("Loudness boost", eq.loudness / 15f, 0f..100f, true, "%d%%") { fx.setLoudness((it * 15).roundToInt()) }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Card(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("Playback speed", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThinSlider(
                        value = ui.speed, onValueChange = { PlayerHub.setSpeedPitch(snap(it), ui.pitch) },
                        valueRange = 0.5f..2f, modifier = Modifier.weight(1f),
                    )
                    Text("%.2fx".format(ui.speed), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                }
                Text("Pitch", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ThinSlider(
                        value = ui.pitch, onValueChange = { PlayerHub.setSpeedPitch(ui.speed, snap(it)) },
                        valueRange = 0.5f..2f, modifier = Modifier.weight(1f),
                    )
                    Text("%.2fx".format(ui.pitch), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                }
                TextButton(onClick = { PlayerHub.setSpeedPitch(1f, 1f) }) { Text("Back to normal") }
            }
        }
        Spacer(Modifier.height(14.dp))
        BounceControl(vm)
    }
}

/** Sticks to 1.00 when you are close, so getting back to normal is easy. */
private fun snap(v: Float): Float = if (kotlin.math.abs(v - 1f) < 0.03f) 1f else (v * 20).roundToInt() / 20f

@Composable
private fun EffectSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, supported: Boolean, fmt: String, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                label, style = MaterialTheme.typography.bodyMedium,
                color = if (supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (supported) fmt.format(value.roundToInt()) else "Not on this device",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ThinSlider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, enabled = supported)
    }
}

/** A vertical slider, built by hand because Material only ships a horizontal one. */
@Composable
private fun BandSlider(level: Int, min: Int, max: Int, label: String, enabled: Boolean, onChange: (Int) -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = if (enabled) SliderBlue else MaterialTheme.colorScheme.outline
    val thumb = fill
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
        Text(
            if (level % 100 == 0) "${if (level > 0) "+" else ""}${level / 100}" else "%+.1f".format(level / 100f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(
            Modifier
                .weight(1f)
                .width(52.dp)
                .pointerInput(min, max) {
                    fun at(y: Float): Int {
                        val pad = 14.dp.toPx()
                        val f = 1f - ((y - pad) / (size.height - 2 * pad)).coerceIn(0f, 1f)
                        return (min + f * (max - min)).roundToInt()
                    }
                    detectTapGestures { onChange(at(it.y)) }
                }
                .pointerInput(min, max) {
                    fun at(y: Float): Int {
                        val pad = 14.dp.toPx()
                        val f = 1f - ((y - pad) / (size.height - 2 * pad)).coerceIn(0f, 1f)
                        return (min + f * (max - min)).roundToInt()
                    }
                    detectDragGestures { change, _ ->
                        change.consume()
                        onChange(at(change.position.y))
                    }
                },
        ) {
            val pad = 14.dp.toPx()
            val cx = size.width / 2
            val h = size.height - 2 * pad
            val frac = ((level - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
            val y = pad + h * (1f - frac)
            val zeroY = pad + h * (1f - (0 - min).toFloat() / (max - min).toFloat())
            drawLine(track, Offset(cx, pad), Offset(cx, pad + h), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            drawLine(fill, Offset(cx, zeroY), Offset(cx, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawRoundRect(
                track, topLeft = Offset(cx - 9.dp.toPx(), zeroY - 1.dp.toPx()), size = Size(18.dp.toPx(), 2.dp.toPx()),
                cornerRadius = CornerRadius(1f, 1f),
            )
            drawCircle(thumb, radius = 6.dp.toPx(), center = Offset(cx, y))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun hzLabel(hz: Float) = if (hz >= 1000f) "${(hz / 1000f).toString().removeSuffix(".0")}k" else hz.toInt().toString()

@Composable
private fun StudioSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: String, enabled: Boolean, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ThinSlider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, enabled = enabled)
    }
}

/** The one-tap effects people know from online edits: 8D, slowed + reverb, nightcore and the rest. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EffectsCard() {
    val s by Studio.state.collectAsStateWithLifecycle()
    Card(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Effects", style = MaterialTheme.typography.titleMedium)
            Text(
                "One tap. Wear headphones for 8D and 16D.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoundFx.entries.forEach { fx ->
                    FilterChip(selected = s.fx == fx, onClick = { PlayerHub.pickFx(fx) }, label = { Text(fx.label) })
                }
            }
            if (s.fx.rotates) {
                StudioSlider("Time for one circle", s.orbitSec, 3f..20f, "%.1f s".format(s.orbitSec), true) { v ->
                    Studio.update { it.copy(orbitSec = v) }
                }
                StudioSlider("Strength", s.depth, 0f..1f, "${(s.depth * 100).roundToInt()}%", true) { v ->
                    Studio.update { it.copy(depth = v) }
                }
            }
        }
    }
}

/** Ten bands an octave apart, in half-decibel steps, applied to everything Sonara plays. */
@Composable
private fun StudioEqCard() {
    val s by Studio.state.collectAsStateWithLifecycle()
    Card(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Studio equalizer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "10 bands, ±12 dB in half-dB steps. Music and video.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = s.eqOn, onCheckedChange = { on -> Studio.update { it.copy(eqOn = on) } })
            }
            Spacer(Modifier.height(8.dp))
            val current = Studio.eqPresetIndex(s)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                itemsIndexed(Studio.eqPresets) { i, p ->
                    FilterChip(selected = s.eqOn && current == i, onClick = { Studio.pickEq(p) }, label = { Text(p.name) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(220.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                StudioDsp.BANDS_HZ.forEachIndexed { i, hz ->
                    BandSlider(
                        level = (s.gains[i] * 100).roundToInt(), min = -1200, max = 1200, label = hzLabel(hz), enabled = s.eqOn,
                        onChange = { Studio.setBand(i, (it / 50f).roundToInt() * 0.5f) },
                    )
                }
            }
            StudioSlider("Preamp", s.preampDb, -12f..12f, "%+.1f dB".format(s.preampDb), s.eqOn) {
                Studio.update { st -> st.copy(preampDb = (it * 2).roundToInt() / 2f) }
            }
            TextButton(onClick = { Studio.resetEq() }) { Text("Reset curve") }
        }
    }
}

/** A Freeverb-style room with the controls a studio reverb has: pre-delay, size, decay, damping, low cut and width. */
@Composable
private fun StudioReverbCard() {
    val s by Studio.state.collectAsStateWithLifecycle()
    Card(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Studio reverb", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Rooms, plates and halls for everything you play.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = s.reverbOn, onCheckedChange = { on -> Studio.update { it.copy(reverbOn = on) } })
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                itemsIndexed(Studio.rooms) { _, r ->
                    FilterChip(selected = false, onClick = { Studio.pickRoom(r) }, label = { Text(r.name) })
                }
            }
            val on = s.reverbOn
            StudioSlider("Mix", s.mix, 0f..1f, "${(s.mix * 100).roundToInt()}%", on) { v -> Studio.update { it.copy(mix = v) } }
            StudioSlider("Size", s.size, 0.5f..2f, "%.2fx".format(s.size), on) { v -> Studio.update { it.copy(size = v) } }
            StudioSlider("Decay", s.decay, 0.2f..8f, "%.1f s".format(s.decay), on) { v -> Studio.update { it.copy(decay = v) } }
            StudioSlider("Pre-delay", s.preDelayMs, 0f..120f, "${s.preDelayMs.roundToInt()} ms", on) { v -> Studio.update { it.copy(preDelayMs = v.roundToInt().toFloat()) } }
            StudioSlider("Damping", s.damping, 0f..1f, "${(s.damping * 100).roundToInt()}%", on) { v -> Studio.update { it.copy(damping = v) } }
            StudioSlider("Low cut", s.lowCutHz, 20f..600f, "${s.lowCutHz.roundToInt()} Hz", on) { v -> Studio.update { it.copy(lowCutHz = v.roundToInt().toFloat()) } }
            StudioSlider("Width", s.width, 0f..1f, "${(s.width * 100).roundToInt()}%", on) { v -> Studio.update { it.copy(width = v) } }
        }
    }
}
