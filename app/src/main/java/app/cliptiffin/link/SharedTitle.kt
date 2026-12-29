package app.cliptiffin.link

/** The title the owner's shared text gives a clip, before any details arrive. TRD section 6.3. */
object SharedTitle {
    private const val MAX_CODE_POINTS = 80
    private val SPACES = Regex("[\\p{Z}\\t]+")
    private const val TRAILING_JUNK = "()[]{}'\"\u2019\u201D\u201C\u2018-\u2013\u2014,.:|"

    /** The subject first, then the text. Null when neither has a word, digit or symbol left. */
    fun from(subject: String?, sharedText: String): String? =
        subject?.let(::candidate) ?: candidate(sharedText)

    private fun candidate(text: String): String? {
        val withoutLinks = LINK_IN_TEXT.replace(text.take(10_000), " ")
        val line = withoutLinks.lineSequence().firstOrNull(::hasContent) ?: return null
        val collapsed = SPACES.replace(line, " ").trim()
        val trimmed = collapsed.trimEnd { it == ' ' || it in TRAILING_JUNK }
        if (trimmed.isEmpty()) return null
        val end = trimmed.offsetByCodePoints(0, minOf(MAX_CODE_POINTS, trimmed.codePointCount(0, trimmed.length)))
        return trimmed.substring(0, end)
    }

    private fun hasContent(line: String): Boolean = line.codePoints().anyMatch { cp ->
        Character.isLetter(cp) || when (Character.getType(cp)) {
            Character.DECIMAL_DIGIT_NUMBER.toInt(), Character.OTHER_SYMBOL.toInt(),
            Character.MATH_SYMBOL.toInt(), Character.CURRENCY_SYMBOL.toInt() -> true
            else -> false
        }
    }
}
