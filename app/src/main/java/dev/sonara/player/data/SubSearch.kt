package dev.sonara.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** One subtitle found. [pid] is opaque: it says which service it came from and what to download. */
data class SubResult(val pid: String, val title: String, val release: String, val year: String, val source: String = "")

/**
 * Looks subtitles up on several free services at once (Podnapisi, OpenSubtitles, and SubDL when a key is set), so a
 * service that is blocked on the person's network does not end the search. Results are tagged with where they came from.
 */
object SubSearch {
    private val tagWords = Regex("(?i)[\\s._\\-\\[(]*((19|20)\\d{2}|(480|576|720|1080|2160)[pi]|4k|bluray|blu-ray|brrip|bdrip|web-?dl|webrip|hdtv|dvdrip|x26[45]|h\\.?26[45]|hevc|remux)\\b.*")

    /** A file name turned into something worth searching: dots and tags dropped, season and episode kept. */
    fun cleanQuery(title: String): String {
        val noExt = title.substringBeforeLast('.', title).let { if (it.length < 3) title else it }
        return noExt.replace('.', ' ').replace('_', ' ').replace(tagWords, "").replace(Regex("\\s+"), " ").trim()
    }

    private val iso3 = mapOf(
        "en" to "eng", "es" to "spa", "fr" to "fre", "de" to "ger", "it" to "ita", "pt" to "por", "ru" to "rus",
        "ar" to "ara", "tr" to "tur", "hi" to "hin", "id" to "ind", "nl" to "dut", "pl" to "pol", "ro" to "rum",
        "el" to "ell", "ko" to "kor", "ja" to "jpn", "zh" to "chi",
    )

    private fun reason(e: Throwable): String = when (e) {
        is java.net.UnknownHostException -> "cannot be resolved on this network"
        is java.net.SocketTimeoutException -> "timed out"
        is javax.net.ssl.SSLException -> "connection was refused"
        else -> e.message?.take(80) ?: e.javaClass.simpleName
    }

    private fun get(url: okhttp3.HttpUrl, headers: Map<String, String> = emptyMap()): ByteArray {
        val rb = Request.Builder().url(url).header("User-Agent", "Sonara/1.0")
        headers.forEach { (k, v) -> rb.header(k, v) }
        NetConn.http.newCall(rb.build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("answered ${r.code}")
            return r.body?.bytes() ?: ByteArray(0)
        }
    }

    // -- Podnapisi ---------------------------------------------------------------------------------------------

    private val podHosts = listOf("www.podnapisi.net", "podnapisi.net")

    private fun <T> podGet(path: String, params: Map<String, String>, read: (ByteArray) -> T): T {
        var last: Exception? = null
        for (h in podHosts) {
            try {
                val b = okhttp3.HttpUrl.Builder().scheme("https").host(h).addPathSegments(path)
                params.forEach { (k, v) -> b.addQueryParameter(k, v) }
                return read(get(b.build()))
            } catch (e: java.io.IOException) {
                last = e
            }
        }
        throw last ?: java.io.IOException("unreachable")
    }

    private fun podSearch(query: String, lang: String): List<SubResult> {
        val xml = String(podGet("subtitles/search/old", mapOf("sXML" to "1", "sK" to query, "sL" to lang)) { it })
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val nodes = doc.getElementsByTagName("subtitle")
        val out = ArrayList<SubResult>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            fun t(tag: String) = e.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
            val pid = t("pid")
            if (pid.isNotBlank()) out += SubResult("pod:$pid", t("title"), t("release"), t("year"), "Podnapisi")
        }
        return out
    }

    // -- OpenSubtitles (the open REST endpoint) ----------------------------------------------------------------

    private fun osSearch(query: String, lang: String): List<SubResult> {
        val l = iso3[lang] ?: "eng"
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("rest.opensubtitles.org")
            .addPathSegment("search").addPathSegment("query-" + query.lowercase()).addPathSegment("sublanguageid-$l").build()
        val arr = org.json.JSONArray(String(get(url, mapOf("X-User-Agent" to "TemporaryUserAgent"))))
        val out = ArrayList<SubResult>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val link = o.optString("SubDownloadLink")
            if (link.isBlank()) continue
            val rel = o.optString("MovieReleaseName").ifBlank { o.optString("SubFileName") }
            out += SubResult("os:$link", o.optString("MovieName"), rel, o.optString("MovieYear"), "OpenSubtitles")
        }
        return out
    }

    // -- SubDL (needs a free key) ------------------------------------------------------------------------------

    private fun dlSearch(query: String, lang: String, key: String): List<SubResult> {
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("api.subdl.com").addPathSegments("api/v1/subtitles")
            .addQueryParameter("api_key", key).addQueryParameter("film_name", query)
            .addQueryParameter("languages", lang.uppercase()).addQueryParameter("subs_per_page", "30").build()
        val arr = org.json.JSONObject(String(get(url))).optJSONArray("subtitles") ?: return emptyList()
        val out = ArrayList<SubResult>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val link = o.optString("url")
            if (link.isBlank()) continue
            out += SubResult("sdl:$link", o.optString("name"), o.optString("release_name"), "", "SubDL")
        }
        return out
    }

    /** Searches every service at the same time. Returns what was found, or throws with each service's own reason. */
    suspend fun search(query: String, lang: String, subdlKey: String = ""): List<SubResult> = withContext(Dispatchers.IO) {
        val jobs = buildList<Pair<String, () -> List<SubResult>>> {
            add("Podnapisi" to { podSearch(query, lang) })
            add("OpenSubtitles" to { osSearch(query, lang) })
            if (subdlKey.isNotBlank()) add("SubDL" to { dlSearch(query, lang, subdlKey.trim()) })
        }
        val outcomes = kotlinx.coroutines.coroutineScope {
            jobs.map { (name, run) ->
                async { name to runCatching { run() } }
            }.awaitAll()
        }
        val found = outcomes.flatMap { it.second.getOrNull().orEmpty() }
        val failed = outcomes.filter { it.second.isFailure }
        if (found.isEmpty() && failed.size == outcomes.size) {
            throw java.io.IOException(failed.joinToString("\n") { "${it.first}: ${reason(it.second.exceptionOrNull()!!)}" } +
                "\nThis network seems to block the subtitle services. Another network or a VPN will work.")
        }
        // Interleave so the first services do not bury the others.
        val groups = outcomes.map { it.second.getOrNull().orEmpty() }
        val mixed = ArrayList<SubResult>()
        var i = 0
        while (mixed.size < found.size) {
            groups.forEach { g -> g.getOrNull(i)?.let { mixed += it } }
            i++
        }
        mixed
    }

    private fun firstSubtitleIn(bytes: ByteArray): Pair<String, ByteArray> {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                val n = entry.name.lowercase()
                if (n.endsWith(".srt") || n.endsWith(".ass") || n.endsWith(".ssa") || n.endsWith(".vtt")) {
                    return entry.name.substringAfterLast('/') to z.readBytes()
                }
            }
        }
        error("That download had no subtitle file in it")
    }

    /** Downloads one result and returns the subtitle file as a name and bytes. */
    suspend fun download(pid: String): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
        val kind = pid.substringBefore(':')
        val ref = pid.substringAfter(':')
        when (kind) {
            "os" -> {
                val raw = get(ref.toHttpUrl(), mapOf("X-User-Agent" to "TemporaryUserAgent"))
                val text = GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
                (ref.substringAfterLast('/').removeSuffix(".gz").ifBlank { "subtitle" }.let { if (it.contains('.')) it else "$it.srt" }) to text
            }
            "sdl" -> firstSubtitleIn(get("https://dl.subdl.com$ref".toHttpUrl()))
            else -> firstSubtitleIn(podGet("subtitles/$ref/download", mapOf("container" to "zip")) { it })
        }
    }
}
