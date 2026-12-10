package dev.sonara.player

import dev.sonara.player.data.Lrc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcTest {
    @Test
    fun parsesTimestampsAndWords() {
        val lines = Lrc.parse("[00:12.50]Hello\n[01:02.5]World\n[00:01]First")
        assertEquals(listOf("First", "Hello", "World"), lines.map { it.text })
        assertEquals(listOf(1000L, 12500L, 62500L), lines.map { it.timeMs })
    }

    @Test
    fun oneLineWithTwoTagsGivesTwoLines() {
        val lines = Lrc.parse("[00:10.00][00:20.00]Chorus")
        assertEquals(2, lines.size)
        assertEquals(10000L, lines[0].timeMs)
        assertEquals("Chorus", lines[1].text)
    }

    @Test
    fun findsTheActiveLine() {
        val lines = Lrc.parse("[00:05.00]a\n[00:10.00]b\n[00:15.00]c")
        assertEquals(-1, Lrc.activeIndex(lines, 4000))
        assertEquals(0, Lrc.activeIndex(lines, 5000))
        assertEquals(1, Lrc.activeIndex(lines, 14999))
        assertEquals(2, Lrc.activeIndex(lines, 99999))
    }

    @Test
    fun tellsPlainTextFromSynced() {
        assertTrue(Lrc.isSynced("[00:01.00]x"))
        assertFalse(Lrc.isSynced("just words"))
    }
}
