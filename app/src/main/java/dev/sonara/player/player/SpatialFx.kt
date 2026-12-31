package dev.sonara.player.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The sample-by-sample part of [SoundFx], on interleaved stereo floats. Plain Kotlin, so it is tested without Android.
 *
 * 8D is one voice circling the head: louder in the near ear, a fraction of a millisecond late in the far one, and
 * duller while it is behind. 16D does the same with the bass and the rest circling in opposite directions.
 */
class SpatialFx(private val rate: Int, private val monoSource: Boolean) {
    /** A one-pole low-pass. Taking its output away from the input gives the matching high-pass. */
    private class LowPass {
        var y = 0f
        fun run(x: Float, a: Float): Float {
            y += a * (x - y)
            return y
        }
    }

    private class Delay(size: Int) {
        private val buf = FloatArray(size)
        private var at = 0

        fun push(v: Float) {
            at = (at + 1) % buf.size
            buf[at] = v
        }

        /** The sample [back] steps ago, blending between neighbours for a fraction. 0 is the one just pushed. */
        fun read(back: Float): Float {
            val whole = back.toInt()
            val part = back - whole
            val i = (at - whole + buf.size) % buf.size
            val j = (i - 1 + buf.size) % buf.size
            return buf[i] * (1f - part) + buf[j] * part
        }

        fun clear() = buf.fill(0f)
    }

    private var fx = SoundFx.OFF
    private var depth = 1f
    private var step = 0.0
    private var angle = 0.0
    private var clock = 0L

    private val delayL = Delay(rate) // one second, far more than any effect here reaches back
    private val delayR = Delay(rate)
    private val filters = Array(8) { LowPass() }

    fun apply(effect: SoundFx, orbitSec: Float, amount: Float) {
        if (effect != fx) {
            reset()
            fx = effect
        }
        depth = amount.coerceIn(0f, 1f)
        step = 2 * PI / (orbitSec.coerceIn(2f, 30f) * rate)
    }

    fun reset() {
        angle = 0.0
        clock = 0L
        delayL.clear()
        delayR.clear()
        filters.forEach { it.y = 0f }
    }

    private fun coef(hz: Float): Float = (1.0 - exp(-2.0 * PI * hz / rate)).toFloat()

    /** Leaves quiet sound alone and rounds off peaks, so an effect that adds level never clips harshly. */
    private fun soft(v: Float): Float {
        val a = abs(v)
        return if (a <= KNEE) v else sign(v) * (KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE)))
    }

    fun process(x: FloatArray, frames: Int) {
        when (fx) {
            SoundFx.EIGHT_D -> rotate(x, frames, split = false)
            SoundFx.SIXTEEN_D -> rotate(x, frames, split = true)
            SoundFx.LOFI -> loFi(x, frames, coef(4500f))
            SoundFx.VAPORWAVE -> loFi(x, frames, coef(6000f))
            SoundFx.UNDERWATER -> underwater(x, frames)
            SoundFx.RADIO -> radio(x, frames)
            SoundFx.KARAOKE -> karaoke(x, frames)
            SoundFx.ECHO -> echo(x, frames)
            SoundFx.WIDE -> wide(x, frames)
            // the rest are speed, pitch and reverb only
            else -> Unit
        }
    }

    private fun rotate(x: FloatArray, frames: Int, split: Boolean) {
        val low = coef(250f)
        val behind = coef(2500f)
        val maxLag = 0.00065f * rate // the longest time a sound takes to get from one ear to the other
        for (f in 0 until frames) {
            val l = x[f * 2]
            val r = x[f * 2 + 1]
            var voice = (l + r) * 0.5f
            var bass = 0f
            if (split) {
                bass = filters[0].run(voice, low)
                voice -= bass
            }
            angle += step
            if (angle > 4 * PI) angle -= 4 * PI // two turns, so the half-speed bass stays continuous
            val pan = sin(angle).toFloat()
            val back = max(0f, -cos(angle).toFloat())

            delayL.push(voice)
            var left = delayL.read(maxLag * max(0f, pan))
            var right = delayL.read(maxLag * max(0f, -pan))
            val dullL = filters[1].run(left, behind)
            val dullR = filters[2].run(right, behind)
            left += (dullL - left) * back
            right += (dullR - right) * back

            val turn = (pan * 0.9f + 1f) * (PI.toFloat() / 4f)
            val level = sqrt(2f) * (1f - 0.2f * back)
            left *= cos(turn) * level
            right *= sin(turn) * level

            if (split) {
                val bassTurn = (-sin(angle / 2).toFloat() * 0.6f + 1f) * (PI.toFloat() / 4f)
                left += bass * cos(bassTurn) * sqrt(2f)
                right += bass * sin(bassTurn) * sqrt(2f)
            }
            x[f * 2] = soft(l + (left - l) * depth)
            x[f * 2 + 1] = soft(r + (right - r) * depth)
        }
    }

    /** Dulled highs, a slow tape wobble and a little warmth. */
    private fun loFi(x: FloatArray, frames: Int, top: Float) {
        val floor = coef(90f)
        for (f in 0 until frames) {
            delayL.push(x[f * 2])
            delayR.push(x[f * 2 + 1])
            val back = rate * (0.003f + 0.0015f * sin(2 * PI * 0.6 * clock++ / rate).toFloat())
            var l = filters[1].run(filters[0].run(delayL.read(back), top), top)
            var r = filters[3].run(filters[2].run(delayR.read(back), top), top)
            l -= filters[4].run(l, floor)
            r -= filters[5].run(r, floor)
            x[f * 2] = tanh(l * 1.3f) / 1.3f
            x[f * 2 + 1] = tanh(r * 1.3f) / 1.3f
        }
    }

    private fun underwater(x: FloatArray, frames: Int) {
        var a = 0f
        for (f in 0 until frames) {
            // the cutoff drifts slowly; it is worked out every 32 frames, which is plenty
            if (f % 32 == 0) a = coef(480f + 180f * sin(2 * PI * 0.35 * clock / rate).toFloat())
            clock++
            val l = filters[2].run(filters[1].run(filters[0].run(x[f * 2], a), a), a)
            val r = filters[5].run(filters[4].run(filters[3].run(x[f * 2 + 1], a), a), a)
            x[f * 2] = soft(l * 1.4f)
            x[f * 2 + 1] = soft(r * 1.4f)
        }
    }

    /** One small speaker: mono, only the middle of the range, slightly overdriven. */
    private fun radio(x: FloatArray, frames: Int) {
        val floor = coef(450f)
        val top = coef(3200f)
        for (f in 0 until frames) {
            var v = (x[f * 2] + x[f * 2 + 1]) * 0.5f
            v -= filters[0].run(v, floor)
            v -= filters[1].run(v, floor)
            v = filters[3].run(filters[2].run(v, top), top)
            v = tanh(v * 3f) * 0.6f
            x[f * 2] = v
            x[f * 2 + 1] = v
        }
    }

    /**
     * Removes what is the same in both ears, which is usually the lead voice, but keeps the bass. A mono song has
     * nothing else in it, so it is left alone.
     */
    private fun karaoke(x: FloatArray, frames: Int) {
        if (monoSource) return
        val low = coef(160f)
        for (f in 0 until frames) {
            val l = x[f * 2]
            val r = x[f * 2 + 1]
            val side = (l - r) * 0.5f
            val bass = filters[1].run(filters[0].run((l + r) * 0.5f, low), low)
            x[f * 2] = soft(bass + side)
            x[f * 2 + 1] = soft(bass - side)
        }
    }

    /** Repeats that bounce from side to side, each quieter than the last. */
    private fun echo(x: FloatArray, frames: Int) {
        val gap = rate * 0.33f - 1f // read before the push, so one step is already counted
        for (f in 0 until frames) {
            val l = x[f * 2]
            val r = x[f * 2 + 1]
            val oldL = delayL.read(gap)
            val oldR = delayR.read(gap)
            delayL.push((l + r) * 0.5f + oldR * 0.4f)
            delayR.push(oldL * 0.7f)
            x[f * 2] = soft(l + oldL * 0.45f)
            x[f * 2 + 1] = soft(r + oldR * 0.45f)
        }
    }

    private fun wide(x: FloatArray, frames: Int) {
        for (f in 0 until frames) {
            val l = x[f * 2]
            val r = x[f * 2 + 1]
            val mid = (l + r) * 0.5f
            var side = (l - r) * 0.9f
            // a mono song has no sides, so a short delayed copy makes some
            if (monoSource) {
                delayL.push(mid)
                side = delayL.read(rate * 0.012f) * 0.35f
            }
            x[f * 2] = soft(mid + side)
            x[f * 2 + 1] = soft(mid - side)
        }
    }

    private companion object {
        const val KNEE = 0.85f
    }
}
