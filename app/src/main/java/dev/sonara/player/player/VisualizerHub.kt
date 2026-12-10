package dev.sonara.player.player

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/** Live spectrum bars from the output mix. Needs the record-audio permission; fails quietly without it. */
class VisualizerHub {
    companion object {
        const val BARS = 40
    }

    private var viz: Visualizer? = null
    private val smooth = FloatArray(BARS)
    private val _bars = MutableStateFlow(FloatArray(BARS))
    val bars: StateFlow<FloatArray> = _bars

    val running: Boolean get() = viz != null

    fun start(session: Int): Boolean {
        stop()
        if (session <= 0) return false
        return try {
            val v = Visualizer(session)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(minOf(1024, range[1]).coerceAtLeast(range[0]))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

                override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) consume(fft)
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.setEnabled(true)
            viz = v
            true
        } catch (_: Throwable) {
            viz = null
            false
        }
    }

    private fun consume(fft: ByteArray) {
        val pairs = fft.size / 2
        if (pairs < 4) return
        val usable = pairs / 2 // the low half carries the music
        val out = FloatArray(BARS)
        for (b in 0 until BARS) {
            // Log-spaced bins so bass gets room and treble is not squashed into one bar.
            val from = 1 + (usable.toFloat().pow(b / BARS.toFloat()) - 1f).toInt()
            val to = max(from + 1, 1 + (usable.toFloat().pow((b + 1) / BARS.toFloat()) - 1f).toInt())
            var peak = 0f
            for (k in from until minOf(to, usable)) {
                val re = fft[2 * k].toFloat()
                val im = fft[2 * k + 1].toFloat()
                peak = max(peak, hypot(re, im))
            }
            val level = (ln(1f + peak) / ln(1f + 181f)).coerceIn(0f, 1f)
            smooth[b] = if (level > smooth[b]) level else smooth[b] * 0.85f + level * 0.15f
            out[b] = smooth[b]
        }
        _bars.value = out
    }

    fun stop() {
        try {
            viz?.setEnabled(false)
            viz?.release()
        } catch (_: Throwable) {
        }
        viz = null
        smooth.fill(0f)
        _bars.value = FloatArray(BARS)
    }
}
