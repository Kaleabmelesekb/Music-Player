package dev.sonara.player

import dev.sonara.player.player.StudioDsp
import dev.sonara.player.player.StudioSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioDspTest {
    private val rate = 44100

    private fun sine(hz: Double, seconds: Double, channels: Int = 2, amp: Float = 0.1f): FloatArray {
        val frames = (rate * seconds).toInt()
        val x = FloatArray(frames * channels)
        for (f in 0 until frames) for (c in 0 until channels) x[f * channels + c] = (amp * sin(2 * PI * hz * f / rate)).toFloat()
        return x
    }

    /** RMS of the second half, after the filters have settled. */
    private fun rms(x: FloatArray, channels: Int = 2): Double {
        val from = x.size / 2
        var sum = 0.0
        for (i in from until x.size step channels) sum += x[i] * x[i]
        return sqrt(sum / ((x.size - from) / channels))
    }

    private fun run(settings: StudioSettings, x: FloatArray, channels: Int = 2): FloatArray {
        val dsp = StudioDsp(rate, channels)
        dsp.apply(settings)
        dsp.process(x, x.size / channels)
        return x
    }

    private fun gainsWith(i: Int, db: Float) = List(10) { if (it == i) db else 0f }

    @Test
    fun flatEqualiserChangesNothing() {
        val input = sine(1000.0, 0.5)
        val out = run(StudioSettings(eqOn = true), input.copyOf())
        for (i in input.indices) assertEquals(input[i], out[i], 1e-6f)
    }

    @Test
    fun boostAtOneKiloHertzRaisesAThousandHertzToneByTheSetAmount() {
        val before = rms(sine(1000.0, 0.5))
        val after = rms(run(StudioSettings(eqOn = true, gains = gainsWith(5, 12f)), sine(1000.0, 0.5)))
        // +12 dB is a factor of 3.98
        assertEquals(3.98, after / before, 0.1)
    }

    @Test
    fun cutAtOneKiloHertzLowersIt() {
        val before = rms(sine(1000.0, 0.5))
        val after = rms(run(StudioSettings(eqOn = true, gains = gainsWith(5, -6f)), sine(1000.0, 0.5)))
        assertEquals(0.501, after / before, 0.03)
    }

    @Test
    fun aBandLeavesDistantFrequenciesAlone() {
        val before = rms(sine(100.0, 0.5))
        val after = rms(run(StudioSettings(eqOn = true, gains = gainsWith(5, 12f)), sine(100.0, 0.5)))
        assertEquals(1.0, after / before, 0.09)
        val hi = rms(sine(12000.0, 0.5))
        val hiAfter = rms(run(StudioSettings(eqOn = true, gains = gainsWith(5, 12f)), sine(12000.0, 0.5)))
        assertEquals(1.0, hiAfter / hi, 0.09)
    }

    @Test
    fun equaliserSwitchedOffPassesSoundThrough() {
        val input = sine(1000.0, 0.3)
        val out = run(StudioSettings(eqOn = false, gains = gainsWith(5, 12f)), input.copyOf())
        for (i in input.indices) assertEquals(input[i], out[i], 1e-6f)
    }

    @Test
    fun preampScalesTheLevel() {
        val before = rms(sine(1000.0, 0.4))
        val after = rms(run(StudioSettings(eqOn = true, preampDb = -6f), sine(1000.0, 0.4)))
        assertEquals(0.501, after / before, 0.01)
    }

    @Test
    fun monoWorksToo() {
        val before = rms(sine(1000.0, 0.5, 1), 1)
        val after = rms(run(StudioSettings(eqOn = true, gains = gainsWith(5, 6f)), sine(1000.0, 0.5, 1), 1), 1)
        assertEquals(1.995, after / before, 0.08)
    }

    @Test
    fun reverbLeavesATailAfterAClick() {
        val frames = rate * 3
        val x = FloatArray(frames * 2)
        x[0] = 0.8f; x[1] = 0.8f
        val out = run(StudioSettings(reverbOn = true, mix = 0.5f, decay = 2f, preDelayMs = 10f), x)
        fun energy(from: Double, to: Double): Double {
            var e = 0.0
            for (f in (from * rate).toInt() until (to * rate).toInt()) e += out[f * 2] * out[f * 2]
            return e
        }
        assertTrue("tail exists", energy(0.2, 0.6) > 1e-6)
        assertTrue("tail fades", energy(2.2, 2.6) < energy(0.2, 0.6))
        assertTrue("finite", out.all { it.isFinite() && abs(it) <= 1f })
    }

    @Test
    fun longerDecayRingsLonger() {
        fun lateEnergy(decay: Float): Double {
            val x = FloatArray(rate * 4 * 2)
            x[0] = 0.8f; x[1] = 0.8f
            val out = run(StudioSettings(reverbOn = true, mix = 0.5f, decay = decay), x)
            var e = 0.0
            for (f in (rate * 1.5).toInt() until (rate * 2.0).toInt()) e += out[f * 2] * out[f * 2]
            return e
        }
        assertTrue(lateEnergy(5f) > lateEnergy(0.8f) * 3)
    }

    @Test
    fun preDelayHoldsTheTailBack() {
        fun earlyEnergy(preMs: Float): Double {
            val x = FloatArray(rate * 2 * 2)
            x[0] = 0.8f; x[1] = 0.8f
            val out = run(StudioSettings(reverbOn = true, mix = 0.6f, preDelayMs = preMs, size = 0.5f), x)
            var e = 0.0
            // skip the dry click at frame 0, look at the first 30 ms
            for (f in 4 until (rate * 0.03).toInt()) e += out[f * 2] * out[f * 2]
            return e
        }
        assertTrue(earlyEnergy(100f) < earlyEnergy(0f))
    }

    @Test
    fun reverbOffIsTransparent() {
        val input = sine(440.0, 0.3)
        val out = run(StudioSettings(reverbOn = false, mix = 1f), input.copyOf())
        for (i in input.indices) assertEquals(input[i], out[i], 1e-6f)
    }

    @Test
    fun zeroWidthGivesIdenticalChannelsInTheTail() {
        val x = FloatArray(rate * 2 * 2)
        x[0] = 0.8f; x[1] = 0.2f
        val out = run(StudioSettings(reverbOn = true, mix = 0.5f, width = 0f), x)
        for (f in (rate * 0.5).toInt() until (rate * 1.0).toInt() step 97) assertEquals(out[f * 2], out[f * 2 + 1], 1e-5f)
    }

    @Test
    fun settingsCanChangeWhileRunning() {
        val dsp = StudioDsp(rate, 2)
        val x = sine(1000.0, 0.2)
        dsp.apply(StudioSettings(eqOn = true, reverbOn = true, size = 2f, decay = 6f))
        dsp.process(x, x.size / 2)
        dsp.apply(StudioSettings(eqOn = true, reverbOn = true, size = 0.5f, decay = 0.3f, gains = gainsWith(3, 9f)))
        val y = sine(1000.0, 0.2)
        dsp.process(y, y.size / 2)
        assertTrue(y.all { it.isFinite() })
    }
}
