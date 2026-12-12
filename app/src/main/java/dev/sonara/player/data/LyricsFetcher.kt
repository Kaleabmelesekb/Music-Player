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

    /** One entry of a lyrics search, with what is needed to pick it. */
    class LyricHit(val title: String, val artist: String, val album: String, val durationMs: Long, val synced: Boolean, val text: String)

    /** A name without the usual noise: "(Radio Edit)", "[Official]", "feat. someone", "- Remastered". */
    fun cleanTitle(t: String): String = t.replace(Regex("[(\\[][^)\\]]*[)\\]]"), " ")
        .replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*"), " ")
        .replace(Regex("\\s+-\\s+.*"), " ").replace(Regex("\\s+"), " ").trim()

    private fun firstArtist(a: String) = a.split('/', ',', '&', ';').first().trim()

    /**
     * Searches for lyrics with the title and artist given, widening step by step: both together, then as one phrase, then
     * with the noise cleaned off, then the title alone. Network trouble is thrown so the screen can say so.
     */
    suspend fun search(title: String, artist: String, durationMs: Long): List<LyricHit> = withContext(Dispatchers.IO) {
        val hits = LinkedHashMap<String, LyricHit>()
        fun collect(json: String?) {
            if (json == null) return
            val arr = try { JSONArray(json) } catch (_: Exception) { return }
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val text = lyricsOf(o) ?: continue
                val hit = LyricHit(
                    o.optString("trackName"), o.optString("artistName"), o.optString("albumName"),
                    (o.optDouble("duration", 0.0) * 1000).toLong(), Lrc.isSynced(text), text,
                )
                hits.putIfAbsent(hit.title.lowercase() + "|" + hit.artist.lowercase() + "|" + hit.durationMs / 1000, hit)
            }
        }
        val ct = cleanTitle(title).ifBlank { title }
        val ca = firstArtist(artist)
        val queries = ArrayList<String>()
        if (title.isNotBlank()) queries += "track_name=${enc(title)}" + if (artist.isNotBlank()) "&artist_name=${enc(artist)}" else ""
        if ((title + artist).isNotBlank()) queries += "q=${enc("$title $artist".trim())}"
        if (ct != title || ca != artist) queries += "q=${enc("$ct $ca".trim())}"
        if (ct.isNotBlank()) queries += "q=${enc(ct)}"
        for (q in queries.distinct()) {
            collect(get("$BASE/search?$q"))
            if (hits.size >= 6) break
        }
        val gap = { h: LyricHit -> if (durationMs > 0 && h.durationMs > 0) kotlin.math.abs(h.durationMs - durationMs) else 0L }
        hits.values.sortedWith(
            compareBy<LyricHit>({ if (gap(it) <= 3000) 0 else if (gap(it) <= 8000) 1 else 2 }, { !it.synced }, { gap(it) }),
        ).take(25)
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
