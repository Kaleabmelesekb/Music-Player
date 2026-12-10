package dev.sonara.player

import dev.sonara.player.data.LyricsFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsFetcherTest {
    @Test
    fun prefersSyncedLyrics() {
        val json = """{"trackName":"A","duration":200,"instrumental":false,"plainLyrics":"hello","syncedLyrics":"[00:01.00] hello"}"""
        assertEquals("[00:01.00] hello", LyricsFetcher.parseOne(json))
    }

    @Test
    fun fallsBackToPlain() {
        val json = """{"trackName":"A","duration":200,"instrumental":false,"plainLyrics":"hello","syncedLyrics":null}"""
        assertEquals("hello", LyricsFetcher.parseOne(json))
    }

    @Test
    fun instrumentalHasNoLyrics() {
        val json = """{"instrumental":true,"plainLyrics":"x","syncedLyrics":"y"}"""
        assertNull(LyricsFetcher.parseOne(json))
    }

    @Test
    fun searchPicksTheClosestLength() {
        val json = """[
            {"duration":300,"plainLyrics":"far"},
            {"duration":201,"plainLyrics":"near"},
            {"duration":260,"syncedLyrics":"[00:00.00] mid"}
        ]"""
        assertEquals("near", LyricsFetcher.pickBest(json, 200_000))
    }

    @Test
    fun searchRejectsWildlyDifferentLengths() {
        val json = """[{"duration":600,"plainLyrics":"other song"}]"""
        assertNull(LyricsFetcher.pickBest(json, 200_000))
    }
}
