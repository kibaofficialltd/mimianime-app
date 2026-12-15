package com.mimianime.app.data.model

data class VttCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

object VttParser {
    private val timeLineRegex = Regex(
        """((?:\d{1,2}:)?\d{2}:\d{2}[.,]\d{3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}[.,]\d{3})"""
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val assTagRegex = Regex("""\{[^}]+\}""")
    private val assDrawRegex = Regex("""^m\s+-?\d+\s+-?\d+\s+[lbsc].*""", RegexOption.IGNORE_CASE)

    fun parse(vttContent: String): List<VttCue> {
        val normalized = vttContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val blocks = normalized.split(Regex("""\n\s*\n"""))
        val cues = mutableListOf<VttCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val timeIdx = lines.indexOfFirst { timeLineRegex.containsMatchIn(it) }
            if (timeIdx == -1) continue

            val m = timeLineRegex.find(lines[timeIdx]) ?: continue
            val startMs = parseTimestampMs(m.groupValues[1])
            val endMs = parseTimestampMs(m.groupValues[2])
            if (endMs <= startMs) continue

            val textLines = lines.drop(timeIdx + 1).mapNotNull { raw ->
                val clean = raw
                    .replace(assTagRegex, "")
                    .replace(htmlTagRegex, "")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replace("&nbsp;", " ")
                    .trim()
                if (clean.isBlank() || assDrawRegex.matches(clean)) null else clean
            }
            if (textLines.isNotEmpty()) {
                cues.add(VttCue(startMs, endMs, textLines.joinToString("\n")))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun activeTextAt(cues: List<VttCue>, positionMs: Long): String {
        if (cues.isEmpty()) return ""
        val active = cues.filter { positionMs in it.startMs..it.endMs }
        if (active.isEmpty()) return ""
        return active.map { it.text }.distinct().joinToString("\n")
    }

    fun pickBestDefaultIndex(tracks: List<SubtitleTrack>): Int {
        if (tracks.isEmpty()) return -1
        fun isFullDialogue(t: SubtitleTrack): Boolean {
            val lbl = t.label.lowercase()
            return !lbl.contains("signs") && !lbl.contains("songs") && !lbl.contains("forced")
        }
        tracks.indexOfFirst { it.isDefault && isFullDialogue(it) }.takeIf { it >= 0 }?.let { return it }
        tracks.indexOfFirst {
            (it.lang.startsWith("en", true) || it.label.contains("english", true)) && isFullDialogue(it)
        }.takeIf { it >= 0 }?.let { return it }
        tracks.indexOfFirst { it.isDefault }.takeIf { it >= 0 }?.let { return it }
        tracks.indexOfFirst { isFullDialogue(it) }.takeIf { it >= 0 }?.let { return it }
        return 0
    }

    private fun parseTimestampMs(ts: String): Long {
        val clean = ts.replace(',', '.')
        val parts = clean.split(':')
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val sParts = parts[2].split('.')
                val s = sParts[0].toLongOrNull() ?: 0L
                val ms = sParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
                ((h * 3600L) + (m * 60L) + s) * 1000L + ms
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val sParts = parts[1].split('.')
                val s = sParts[0].toLongOrNull() ?: 0L
                val ms = sParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
                ((m * 60L) + s) * 1000L + ms
            }
            else -> 0L
        }
    }
}
