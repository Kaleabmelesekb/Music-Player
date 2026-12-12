package dev.sonara.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class SubResult(val pid: String, val title: String, val release: String, val year: String)

/** Looks subtitles up on podnapisi.net, which needs no account. */
object SubSearch {
    private const val BASE = "https://www.podnapisi.net/subtitles/"
    private val tagWords = Regex("(?i)[\\s._\\-\\[(]*((19|20)\\d{2}|(480|576|720|1080|2160)[pi]|4k|bluray|blu-ray|brrip|bdrip|web-?dl|webrip|hdtv|dvdrip|x26[45]|h\\.?26[45]|hevc|remux)\\b.*")

    /** A file name turned into something worth searching: dots and tags dropped, season and episode kept. */
    fun cleanQuery(title: String): String {
        val noExt = title.substringBeforeLast('.', title).let { if (it.length < 3) title else it }
        return noExt.replace('.', ' ').replace('_', ' ').replace(tagWords, "").replace(Regex("\\s+"), " ").trim()
    }

    suspend fun search(query: String, lang: String): List<SubResult> = withContext(Dispatchers.IO) {
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("www.podnapisi.net").addPathSegments("subtitles/search/old")
            .addQueryParameter("sXML", "1").addQueryParameter("sK", query).addQueryParameter("sL", lang).build()
        val xml = NetConn.http.newCall(Request.Builder().url(url).header("User-Agent", "Sonara/1.0").build()).execute().use { r ->
            if (!r.isSuccessful) error("The subtitle service answered ${r.code}")
            r.body?.string().orEmpty()
        }
        val doc = try {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (_: Throwable) {
            error("The subtitle service sent something unreadable")
        }
        val nodes = doc.getElementsByTagName("subtitle")
        val out = ArrayList<SubResult>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            fun t(tag: String) = e.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
            val pid = t("pid")
            if (pid.isNotBlank()) out += SubResult(pid, t("title"), t("release"), t("year"))
        }
        out
    }

    /** Downloads one result and returns the subtitle file inside its zip, as a name and bytes. */
    suspend fun download(pid: String): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("www.podnapisi.net").addPathSegments("subtitles/$pid/download")
            .addQueryParameter("container", "zip").build()
        val bytes = NetConn.http.newCall(Request.Builder().url(url).header("User-Agent", "Sonara/1.0").build()).execute().use { r ->
            if (!r.isSuccessful) error("The subtitle service answered ${r.code}")
            r.body?.bytes() ?: ByteArray(0)
        }
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val entry = z.nextEntry ?: break
                val n = entry.name.lowercase()
                if (n.endsWith(".srt") || n.endsWith(".ass") || n.endsWith(".ssa") || n.endsWith(".vtt")) {
                    return@withContext entry.name.substringAfterLast('/') to z.readBytes()
                }
            }
        }
        error("That download had no subtitle file in it")
    }
}
