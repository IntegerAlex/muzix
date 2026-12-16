package com.muzix.app.ui.screens.lyrics

/** One lyric line, timestamped in milliseconds from the start of the track. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Parses LRC lyrics into timed lines.
 *
 * Supported timestamp forms: `[mm:ss]`, `[mm:ss.xx]` (centiseconds) and
 * `[mm:ss.xxx]` (milliseconds), several per line, with `mm` up to three digits.
 * Metadata tags (`[ar:...]`, `[ti:...]`, `[offset:...]`, ...) are ignored. Input
 * with no timestamps at all is treated as plain text and spread evenly over
 * [DEFAULT_PLAIN_DURATION_MS]. The result is sorted by time (stable, so lines
 * sharing a timestamp keep document order).
 */
object LrcParser {

    /** Assumed track length for plain-text lyrics that carry no timestamps. */
    const val DEFAULT_PLAIN_DURATION_MS = 180_000L

    private val Timestamp = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:\\.(\\d{1,3}))?\\]")

    /** `[ar:Artist]`, `[ti:Title]`, `[offset:250]`: a tag, never a lyric. */
    private val MetadataTag = Regex("^\\[[a-zA-Z]+:[^\\]]*]$")

    fun parse(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.lines()

        if (lines.none { Timestamp.containsMatchIn(it) }) return distributePlainText(lines)

        val parsed = ArrayList<LyricLine>()
        for (line in lines) {
            val stamps = Timestamp.findAll(line).toList()
            if (stamps.isEmpty()) continue
            val text = line.substring(stamps.last().range.last + 1).trim()
            if (text.isEmpty()) continue
            for (stamp in stamps) {
                val minutes = stamp.groupValues[1].toLong()
                val seconds = stamp.groupValues[2].toLong()
                val fraction = stamp.groupValues[3]
                // "5" -> 500ms, "50" -> 500ms, "123" -> 123ms.
                val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
                parsed += LyricLine(minutes * 60_000L + seconds * 1_000L + millis, text)
            }
        }
        return parsed.sortedBy { it.timeMs }
    }

    private fun distributePlainText(lines: List<String>): List<LyricLine> {
        val texts = lines
            .map { it.trim() }
            .filter { it.isNotEmpty() && !MetadataTag.matches(it) }
        if (texts.isEmpty()) return emptyList()
        val step = DEFAULT_PLAIN_DURATION_MS / texts.size
        return texts.mapIndexed { index, text -> LyricLine(index * step, text) }
    }
}
