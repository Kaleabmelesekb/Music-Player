package dev.sonara.player.data

data class LrcLine(val timeMs: Long, val text: String)

/** Reads synced lyrics in the common `[mm:ss.xx] words` form. */
object Lrc {
    private val tag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun isSynced(text: String): Boolean = tag.containsMatchIn(text)

    fun parse(text: String): List<LrcLine> {
        val out = ArrayList<LrcLine>()
        for (raw in text.lines()) {
            val matches = tag.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val words = raw.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').take(3).toLong()
                out += LrcLine((min * 60 + sec) * 1000 + ms, words)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    /** The index of the line being sung at [posMs], or -1 before the first one. */
    fun activeIndex(lines: List<LrcLine>, posMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= posMs) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }
}
