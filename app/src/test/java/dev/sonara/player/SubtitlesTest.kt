package dev.sonara.player

import dev.sonara.player.data.Subtitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlesTest {
    private val srt = "1\n00:00:01,000 --> 00:00:03,500\n<i>Hello</i> there\n\n2\n00:01:02,250 --> 00:01:04,000\nSecond\nline\n"

    @Test
    fun readsSrtAndStripsTags() {
        val cues = Subtitles.parse("a.srt", srt.toByteArray())
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Hello there", cues[0].text)
        assertEquals(62_250L, cues[1].startMs)
        assertEquals("Second\nline", cues[1].text)
    }

    @Test
    fun readsWebVttWithShortTimes() {
        val vtt = "WEBVTT\n\n00:05.000 --> 00:07.500\nShort form\n\n01:00:00.000 --> 01:00:02.000\nLong form\n"
        val cues = Subtitles.parse("a.vtt", vtt.toByteArray())
        assertEquals(2, cues.size)
        assertEquals(5000L, cues[0].startMs)
        assertEquals(3_600_000L, cues[1].startMs)
    }

    @Test
    fun readsAssUsingTheFormatLine() {
        val ass = """
            [Script Info]
            Title: x

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\i1}Hi, there{\i0}\Nsecond
        """.trimIndent()
        val cues = Subtitles.parse("a.ass", ass.toByteArray())
        assertEquals(1, cues.size)
        assertEquals(1500L, cues[0].startMs)
        assertEquals("Hi, there\nsecond", cues[0].text)
    }

    @Test
    fun fallsBackToWindows1252() {
        // "café" with é as the single byte 0xE9 is not valid UTF-8.
        val bytes = "1\n00:00:01,000 --> 00:00:02,000\ncaf".toByteArray() + byteArrayOf(0xE9.toByte())
        val cues = Subtitles.parse("a.srt", bytes)
        assertEquals("café", cues[0].text)
    }

    @Test
    fun findsTheLineForAPositionWithDelay() {
        val cues = Subtitles.parse("a.srt", srt.toByteArray())
        assertEquals("Hello there", Subtitles.activeAt(cues, 2000).single().text)
        assertTrue(Subtitles.activeAt(cues, 500).isEmpty())
        assertTrue(Subtitles.activeAt(cues, 4000).isEmpty())
        // A delay of +2 s moves the line from 1.0-3.5 s to 3.0-5.5 s.
        assertEquals("Hello there", Subtitles.activeAt(cues, 4000, delayMs = 2000).single().text)
        // A negative delay brings lines earlier.
        assertEquals("Second\nline", Subtitles.activeAt(cues, 61_000, delayMs = -1500).single().text)
    }
}
