package app.cliptiffin.transcript

/** Writes a transcript for other programs (TRD section 9.5). The numbers are 0 to 9 whatever the phone's language is. */
object TranscriptExporter {

    /** One line each, without a line break at the end. A time only where it is known. */
    fun toTxt(segments: List<Segment>, withTimes: Boolean): String = segments.joinToString("\n") {
        if (withTimes && it.startMs >= 0) "[${clock(it.startMs)}] ${it.text}" else it.text
    }

    /** A line without a time follows the one before it and lasts a second. */
    fun toSrt(segments: List<Segment>): String {
        var last = 0L
        // The next known start for each line, read from the end.
        val nextStart = LongArray(segments.size) { -1 }
        for (i in segments.size - 2 downTo 0) nextStart[i] = segments[i + 1].startMs.takeIf { it >= 0 } ?: nextStart[i + 1]
        return buildString {
            segments.forEachIndexed { i, segment ->
                val start = segment.startMs.takeIf { it >= 0 } ?: last
                val end = when {
                    segment.startMs < 0 -> start + LINE_MS
                    segment.endMs > start -> segment.endMs
                    nextStart[i] > start -> nextStart[i]
                    else -> start + LINE_MS
                }
                last = end
                if (i > 0) append("\n\n")
                // An arrow in the text could be taken for a new time.
                append(i + 1).append('\n').append(srtTime(start)).append(" --> ").append(srtTime(end)).append('\n').append(oneSpace(segment.text).replace("-->", "->"))
            }
            if (isNotEmpty()) append('\n')
        }
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
    }

    private fun srtTime(ms: Long) = "${two(ms / 3_600_000)}:${two(ms / 60_000 % 60)}:${two(ms / 1000 % 60)},${(ms % 1000).toString().padStart(3, '0')}"

    private fun two(number: Long) = number.toString().padStart(2, '0')

    private const val LINE_MS = 1_000L
}
