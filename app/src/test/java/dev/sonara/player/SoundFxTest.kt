package dev.sonara.player

import dev.sonara.player.player.SoundFx
import dev.sonara.player.player.SpatialFx
import dev.sonara.player.player.StudioDsp
import dev.sonara.player.player.StudioSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundFxTest {
    private val rate = 44100

    /** A stereo tone; [right] sets the right channel's level compared with the left one. */
    private fun tone(hz: Double, seconds: Double, amp: Float = 0.3f, right: Float = 1f): FloatArray {
        val x = FloatArray((rate * seconds).toInt() * 2)
        for (f in 0 until x.size / 2) {
            val v = (amp * sin(2 * PI * hz * f / rate)).toFloat()
            x[f * 2] = v
            x[f * 2 + 1] = v * right
        }
        return x
    }

    private fun run(fx: SoundFx, x: FloatArray, mono: Boolean = false, orbit: Float = 8f, depth: Float = 1f): FloatArray {
        val space = SpatialFx(rate, mono)
        space.apply(fx, orbit, depth)
        space.process(x, x.size / 2)
        return x
    }

    /** RMS of one ear between two times, in seconds. */
    private fun rms(x: FloatArray, ear: Int, from: Double, to: Double): Double {
        var sum = 0.0
        val a = (from * rate).toInt()
        val b = (to * rate).toInt()
        for (f in a until b) sum += x[f * 2 + ear] * x[f * 2 + ear]
        return sqrt(sum / (b - a))
    }

    @Test
    fun eightDMovesTheSoundFromRightToLeft() {
        val out = run(SoundFx.EIGHT_D, tone(500.0, 8.0))
        // a quarter of the way round it is at the right ear, three quarters round at the left
        assertTrue(rms(out, 1, 1.9, 2.1) > rms(out, 0, 1.9, 2.1) * 4)
        assertTrue(rms(out, 0, 5.9, 6.1) > rms(out, 1, 5.9, 6.1) * 4)
    }

    @Test
    fun eightDAtZeroStrengthChangesNothing() {
        val input = tone(500.0, 0.5, right = 0.5f)
        val out = run(SoundFx.EIGHT_D, input.copyOf(), depth = 0f)
        for (i in input.indices) assertEquals(input[i], out[i], 1e-6f)
    }

    @Test
    fun karaokeRemovesACentredVoiceAndKeepsBass() {
        val voice = run(SoundFx.KARAOKE, tone(1500.0, 0.5))
        assertTrue(rms(voice, 0, 0.25, 0.5) < 0.01)
        val bass = run(SoundFx.KARAOKE, tone(50.0, 0.5))
        assertTrue(rms(bass, 0, 0.25, 0.5) > 0.15)
    }

    @Test
    fun karaokeLeavesAMonoSongAlone() {
        val input = tone(1500.0, 0.3)
        val out = run(SoundFx.KARAOKE, input.copyOf(), mono = true)
        for (i in input.indices) assertEquals(input[i], out[i], 1e-6f)
    }

    @Test
    fun underwaterMufflesHighNotes() {
        val input = tone(6000.0, 0.5)
        val out = run(SoundFx.UNDERWATER, input.copyOf())
        assertTrue(rms(out, 0, 0.25, 0.5) < rms(input, 0, 0.25, 0.5) * 0.05)
    }

    @Test
    fun echoRepeatsAfterAThirdOfASecond() {
        val x = FloatArray(rate * 2)
        x[0] = 0.8f
        x[1] = 0.8f
        val out = run(SoundFx.ECHO, x)
        assertTrue(rms(out, 0, 0.32, 0.34) > 0.005)
        assertEquals(0.0, rms(out, 0, 0.1, 0.3), 1e-9)
    }

    @Test
    fun everyEffectStaysInRangeOnLoudSound() {
        for (fx in SoundFx.entries) {
            val dsp = StudioDsp(rate, 2)
            dsp.apply(StudioSettings(fx = fx))
            val x = tone(220.0, 2.0, amp = 1f, right = -0.7f)
            dsp.process(x, x.size / 2)
            assertTrue(fx.name, x.all { it.isFinite() && abs(it) <= 1f })
        }
    }

    @Test
    fun noEffectChangesNothing() {
        val input = tone(440.0, 0.3, right = 0.2f)
        val x = input.copyOf()
        val dsp = StudioDsp(rate, 2)
        dsp.apply(StudioSettings(fx = SoundFx.OFF))
        dsp.process(x, x.size / 2)
        for (i in input.indices) assertEquals(input[i], x[i], 1e-6f)
    }
}
