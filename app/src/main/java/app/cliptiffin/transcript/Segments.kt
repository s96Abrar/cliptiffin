package app.cliptiffin.transcript

/** More lines than twelve hours of speech have. A list this long still scrolls and saves quickly. */
const val MOST_LINES = 50_000

/** A longer line is cut in pieces: one that fills megabytes can't be drawn, and the database can't hand it back. */
const val LONGEST_LINE = 2_000

/** What every way into the app ends with: one tidy line each, none empty, none endless. */
internal fun tidied(segments: List<Segment>): List<Segment> = segments.asSequence()
    .flatMap { segment -> pieces(oneSpace(segment.text)).map { segment.copy(text = it) } }
    .take(MOST_LINES)
    .toList()

/** Line breaks, tabs and runs of spaces become one space. Other control characters go. Joiners inside words stay. */
internal fun oneSpace(text: String): String = buildString(text.length.coerceAtMost(LONGEST_LINE * 2)) {
    var gap = false
    for (char in text) {
        when {
            char.isWhitespace() -> gap = isNotEmpty()
            char.isISOControl() || char == '\uFEFF' -> Unit
            else -> {
                if (gap) append(' ')
                gap = false
                append(char)
            }
        }
    }
}

/** Cuts at the last space that fits. A text without spaces is cut where no character, and no letter with its signs, breaks. */
private fun pieces(text: String): Sequence<String> = sequence {
    var from = 0
    while (text.length - from > LONGEST_LINE) {
        val end = from + LONGEST_LINE
        val space = (end downTo from + 1).firstOrNull { text[it] == ' ' }
        var cut = space ?: end
        if (cut == end) while (cut > end - LONGEST_CLUSTER && belongsToPrevious(text, cut)) cut--
        yield(text.substring(from, cut))
        from = if (text[cut] == ' ') cut + 1 else cut
    }
    if (from < text.length) yield(text.substring(from))
}

private const val LONGEST_CLUSTER = 32

/** Would a cut before [index] take a sign, a joiner or half a character from its letter? */
internal fun belongsToPrevious(text: String, index: Int): Boolean {
    if (index <= 0 || index >= text.length) return false
    if (text[index].isLowSurrogate() && text[index - 1].isHighSurrogate()) return true
    val before = text.codePointBefore(index)
    return isMark(text.codePointAt(index)) || text[index] == JOINER || text[index] == NON_JOINER || text[index - 1] == JOINER || isVirama(before)
}

internal const val JOINER = '\u200D'
internal const val NON_JOINER = '\u200C'

internal fun isMark(code: Int): Boolean = when (Character.getType(code).toByte()) {
    Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
    else -> false
}

/** The sign that joins the next consonant to this one, in the scripts of South Asia: ক্ + ষ = ক্ষ. */
private fun isVirama(code: Int): Boolean = code in 0x0900..0x0DFF && (code and 0x7F == 0x4D || code == 0x0DCA)
