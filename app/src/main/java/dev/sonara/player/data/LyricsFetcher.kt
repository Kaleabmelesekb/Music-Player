package dev.sonara.player.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Looks a song up on LRCLIB, a free community lyrics database that needs no account.
 * Nothing is sent until the person taps "Find online", and only the title, artist, album and length go out.
 */
object LyricsFetcher {
    private const val BASE = "https://lrclib.net/api"
    private const val AGENT = "Sonara/1.0 (https://github.com/Kaleabmelesekb/Music-Player)"

    /** Synced lyrics if the song has them, plain ones if not, or null when nothing is found or the network fails. */
    suspend fun find(song: Song): String? = withContext(Dispatchers.IO) {
        try {
            val exact = buildString {
                append("$BASE/get?track_name=${enc(song.title)}")
                if (song.artist != UNKNOWN_ARTIST) append("&artist_name=${enc(song.artist)}")
                if (song.album != UNKNOWN_ALBUM) append("&album_name=${enc(song.album)}")
                append("&duration=${song.durationMs / 1000}")
            }
            // /get insists on an artist, so a song without one goes straight to search.
            if (song.artist != UNKNOWN_ARTIST) {
                get(exact)?.let { parseOne(it) }?.let { return@withContext it }
            }
            val q = if (song.artist != UNKNOWN_ARTIST) "${song.title} ${song.artist}" else song.title
            get("$BASE/search?q=${enc(q)}")?.let { pickBest(it, song.durationMs) }
        } catch (_: Exception) {
            null
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", AGENT)
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** The lyrics in one /get answer, synced before plain. */
    fun parseOne(json: String): String? = try {
        lyricsOf(JSONObject(json))
    } catch (_: Exception) {
        null
    }

    /** The best entry of a /search answer: it has lyrics and its length is closest to the song's. */
    fun pickBest(json: String, durationMs: Long): String? = try {
        val arr = JSONArray(json)
        var best: String? = null
        var bestGap = Double.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val text = lyricsOf(o) ?: continue
            val gap = kotlin.math.abs(o.optDouble("duration", 0.0) * 1000 - durationMs)
            if (gap < bestGap) {
                best = text
                bestGap = gap
            }
        }
        // A match whose length is far off is probably a different recording.
        if (bestGap > 8000 && durationMs > 0) null else best
    } catch (_: Exception) {
        null
    }

    private fun lyricsOf(o: JSONObject): String? {
        if (o.optBoolean("instrumental", false)) return null
        val synced = o.optString("syncedLyrics", "")
        if (synced.isNotBlank() && synced != "null") return synced
        val plain = o.optString("plainLyrics", "")
        return plain.takeIf { it.isNotBlank() && it != "null" }
    }
}
