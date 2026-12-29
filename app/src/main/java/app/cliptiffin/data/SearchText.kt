package app.cliptiffin.data

import java.text.Normalizer

private const val MAX_WORDS = 20
// Invisible joiners, and NUL: SQLite stops reading a text there.
private val JOINERS = Regex("[\\u200C\\u200D\\u0000]")
// Arabic vowel marks, Quran signs and the stretching line. Most people type without them. Letters such as أ stay.
private val ARABIC_MARKS = Regex(
    "[\\u0610-\\u061A\\u0640\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E4\\u06E7\\u06E8\\u06EA-\\u06ED\\u08D3-\\u08E1\\u08E3-\\u08FF]",
)
private val SPACES = Regex("[\\p{Z}\\t]+")
private val LINE_BREAKS = Regex("\\r\\n|[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]")

/**
 * The one spelling used in clip_fts and in every query. Keyboards write some Bangla letters (ড়, ঢ়, য়) as one
 * character or as two, joiners are invisible, and Arabic is written with or without vowel marks. Without this, a word
 * could miss itself. The index holds this spelling; the screens show the original.
 */
fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC).replace(JOINERS, "").replace(ARABIC_MARKS, "")

/** One line for each segment, so that counting line breaks gives the segment's idx (TRD §9.5). */
fun searchBody(texts: List<String>): String = texts.joinToString("\n") { searchable(oneLine(it)) }

fun oneLine(text: String): String = text.replace(LINE_BREAKS, " ")

/** `"word*"` for each typed word, or null when nothing can be searched. The star must be inside the quotes. */
fun searchWords(typed: String): String? = searchable(oneLine(typed)).split(SPACES)
    .map { it.replace("\"", "").replace("*", "").replace('^', ' ') }      // ^ means "first word" to FTS4
    .filter { word -> word.codePoints().anyMatch { Character.isLetterOrDigit(it) } }
    .take(MAX_WORDS)
    .joinToString(" ") { "\"$it*\"" }
    .ifEmpty { null }
