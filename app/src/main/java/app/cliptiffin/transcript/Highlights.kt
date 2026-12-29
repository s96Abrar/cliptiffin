package app.cliptiffin.transcript

import app.cliptiffin.data.SearchHit
import java.text.Normalizer

/** A text with the places to mark. The ranges are in order and never overlap. */
data class Marked(val text: String, val places: List<IntRange>)

/**
 * Which letters of a text to mark for a search (S-04, S-08). It compares like the index does (see searchable): capitals, accents,
 * joiners and Arabic vowel marks don't matter, vowel signs do. A place always begins and ends between two whole letters, so
 * no Bangla sign is parted from its letter. Pure Kotlin, and linear in the length of the text.
 */
object Highlights {
    private const val MOST_PLACES = 200
    private const val BEFORE = 40
    private const val AROUND = 60
    private const val LONGEST = 240

    /** For the search in all clips: whole words, or the beginning of one. */
    fun ofWords(text: String, typed: String): List<IntRange> {
        // "don't" is two words to the index, which must then follow each other.
        val asked = typed.split(' ', '\t', '\n').map { part -> Folded(part).let { folded -> folded.words().map { folded.text.substring(it.first, it.last + 1) } } }.filter { it.isNotEmpty() }
        if (asked.isEmpty()) return emptyList()
        val folded = Folded(text)
        val words = folded.words()
        val found = mutableListOf<IntRange>()
        for (index in words.indices) {
            for (parts in asked) {
                if (index + parts.size > words.size) continue
                val fits = parts.indices.all { n ->
                    val word = words[index + n]
                    val same = folded.text.startsWith(parts[n], word.first)
                    same && (n == parts.lastIndex && parts[n].length <= word.last - word.first + 1 || parts[n].length == word.last - word.first + 1)
                }
                if (fits) found += folded.place(words[index].first, words[index + parts.lastIndex].first + parts.last().length)
            }
            if (found.size >= MOST_PLACES) break
        }
        return joined(found)
    }

    /** For "Find in this text": also in the middle of a word. */
    fun ofPart(text: String, typed: String): List<IntRange> = ofPart(Folded(text), Folded(typed.trim()).text)

    internal fun ofPart(folded: Folded, part: String): List<IntRange> {
        if (part.isEmpty()) return emptyList()
        val found = mutableListOf<IntRange>()
        var from = folded.text.indexOf(part)
        while (from >= 0 && found.size < MOST_PLACES) {
            found += folded.place(from, from + part.length)
            from = folded.text.indexOf(part, from + part.length)
        }
        return joined(found)
    }

    /** What S-08 shows of the text: the end of the line before, the line with the match cut so that the match can be seen, and the next line. */
    fun around(hit: SearchHit, typed: String): Marked {
        val at = if (hit.segmentIndex == 0) 0 else 1
        val line = hit.lines.getOrNull(at)?.text ?: return Marked("", emptyList())
        val first = ofWords(line, typed).firstOrNull()?.first ?: 0
        val start = if (first <= AROUND) 0 else cut(line, first - BEFORE)
        val end = if (line.length - start <= LONGEST) line.length else cut(line, start + LONGEST)
        val text = buildString {
            hit.lines.getOrNull(at - 1)?.text?.takeIf { start == 0 }?.let { before ->
                val from = if (before.length <= AROUND) 0 else cut(before, before.length - AROUND)
                if (from > 0) append('…')
                append(before, from, before.length).append(' ')
            }
            if (start > 0) append('…')
            append(line, start, end)
            if (end < line.length) append('…') else hit.lines.getOrNull(at + 1)?.text?.let { append(' ').append(it, 0, if (it.length <= LONGEST) it.length else cut(it, LONGEST)) }
        }
        return Marked(text, ofWords(text, typed))
    }

    /** The beginning of a word near [index], or at least of a letter. */
    private fun cut(text: String, index: Int): Int {
        for (at in index..minOf(index + AROUND / 2, text.length - 1)) if (text[at] == ' ') return at + 1
        var at = index
        while (at > 0 && belongsToPrevious(text, at)) at--
        return at
    }

    private fun joined(found: List<IntRange>): List<IntRange> {
        val result = mutableListOf<IntRange>()
        for (range in found.sortedBy { it.first }) {
            val last = result.lastOrNull()
            if (last != null && range.first <= last.last) result[result.lastIndex] = last.first..maxOf(last.last, range.last) else result += range
        }
        return result
    }
}

/** [original] in the spelling that is compared, and the way back from each of its characters. */
internal class Folded(private val original: String) {
    val text: String
    private val starts: IntArray
    private val ends: IntArray

    init {
        val folded = StringBuilder(original.length)
        var froms = IntArray(original.length + 8)
        var tos = IntArray(original.length + 8)
        var index = 0
        while (index < original.length) {
            val code = original.codePointAt(index)
            val next = index + Character.charCount(code)
            val from = folded.length
            when {
                code < 0x80 -> folded.append(Character.toLowerCase(code.toChar()))
                isLeftOut(code) -> Unit
                // أ stays another letter than ا, as in the index.
                code in 0x0600..0x08FF -> folded.appendCodePoint(code)
                else -> for (char in Normalizer.normalize(String(Character.toChars(Character.toLowerCase(code))), Normalizer.Form.NFD)) if (!isLeftOut(char.code)) folded.append(char)
            }
            if (folded.length > froms.size) {
                froms = froms.copyOf(folded.length * 2)
                tos = tos.copyOf(folded.length * 2)
            }
            for (at in from until folded.length) {
                froms[at] = index
                tos[at] = next
            }
            index = next
        }
        text = folded.toString()
        starts = froms
        ends = tos
    }

    private fun isLeftOut(code: Int) = when (code) {
        in 0x0300..0x036F, 0x200C, 0x200D, 0, in 0x0610..0x061A, 0x0640, in 0x064B..0x065F, 0x0670, in 0x06D6..0x06DC, in 0x06DF..0x06E4,
        0x06E7, 0x06E8, in 0x06EA..0x06ED, in 0x08D3..0x08E1, in 0x08E3..0x08FF,
        -> true
        else -> false
    }

    /** The runs of letters, digits and signs. */
    fun words(): List<IntRange> = buildList {
        var start = -1
        var index = 0
        while (index < text.length) {
            val code = text.codePointAt(index)
            if (Character.isLetterOrDigit(code) || isMark(code)) {
                if (start < 0) start = index
            } else if (start >= 0) {
                add(start until index)
                start = -1
            }
            index += Character.charCount(code)
        }
        if (start >= 0) add(start until text.length)
    }

    /** From a place in [text] to whole letters of the original. */
    fun place(from: Int, until: Int): IntRange {
        var start = starts[from]
        var end = ends[until - 1]
        while (belongsToPrevious(original, start)) start--
        while (belongsToPrevious(original, end)) end++
        return start until end
    }
}
