package app.cliptiffin.transcript

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the caption files that the engine fetches and the owner picks (TRD section 9.2). Pure Kotlin, and every step is linear. */
object CaptionParser {
    /** An empty list means "no captions". Whatever is in [content], no exception comes out. */
    fun parse(content: String, extension: String, automatic: Boolean): List<Segment> {
        val text = content.removePrefix("\uFEFF")
        val found = when (extension.lowercase()) {
            "json3" -> json3(text)
            "vtt", "srt" -> cues(text).let { if (automatic || WORD_TIME.containsMatchIn(text)) withoutRepeats(it) else it }
                .map { Segment(it.startMs, it.endMs.coerceAtLeast(it.startMs), it.lines.joinToString(" ")) }
            else -> return emptyList()
        }
        return tidied(found.sortedBy { it.startMs })
    }

    // --- json3, YouTube's own ---

    @Serializable private class Events(val events: List<Event> = emptyList())
    @Serializable private class Event(val tStartMs: Long = 0, val dDurationMs: Long = 0, val segs: List<Piece?>? = null)
    @Serializable private class Piece(val utf8: String? = null)

    private val json = Json { ignoreUnknownKeys = true }

    private fun json3(text: String): List<Segment> {
        val events = try {
            json.decodeFromString<Events>(text).events
        } catch (_: IllegalArgumentException) {                         // SerializationException is one
            return emptyList()
        }
        val lines = events.filter { it.tStartMs in 0..LONGEST_MS }.mapNotNull { event ->
            val words = event.segs.orEmpty().joinToString("") { it?.utf8.orEmpty() }
            Segment(event.tStartMs, event.tStartMs + event.dDurationMs.coerceIn(0, LONGEST_MS), words).takeIf { words.isNotBlank() }
        }.sortedBy { it.startMs }
        return lines.mapIndexed { index, line ->
            val next = lines.getOrNull(index + 1)?.startMs ?: return@mapIndexed line
            line.copy(endMs = line.endMs.coerceAtMost(next))
        }
    }

    // --- vtt and srt ---

    private class Cue(val startMs: Long, val endMs: Long, val lines: List<String>)

    private fun cues(text: String): List<Cue> {
        val found = mutableListOf<Cue>()
        var times: Pair<Long, Long>? = null
        val lines = mutableListOf<String>()
        fun finish() {
            times?.let { (start, end) -> found += Cue(start, end, lines.map { plain(it).trim() }.filter { it.isNotEmpty() }) }
            times = null
            lines.clear()
        }
        for (line in text.lineSequence()) {
            val next = timesOf(line)
            when {
                next != null -> {
                    // Some files leave out the empty line. Then the number of this cue was taken for text.
                    if (lines.lastOrNull()?.let { it.isNotEmpty() && it.all(Char::isDigit) } == true) lines.removeAt(lines.lastIndex)
                    finish()
                    times = next
                }
                line.isEmpty() -> finish()                              // a line with a space belongs to the cue
                times != null -> lines += line
            }
        }
        finish()
        return found
    }

    /** `00:00:01.000 --> 00:00:02,000 align:start`. Null for any other line. */
    internal fun timesOf(line: String): Pair<Long, Long>? {
        val arrow = line.indexOf("-->")
        if (arrow < 0 || arrow > LONGEST_TIME) return null
        val start = timeOf(line.substring(0, arrow).trim()) ?: return null
        val end = timeOf(line.substring(arrow + 3).trimStart().substringBefore(' ').substringBefore('\t').trim()) ?: return null
        return start to end
    }

    // [0-9] and not \d: on a phone \d takes the digits of every script.
    private val TIME = Regex("(?:([0-9]{1,3}):)?([0-5]?[0-9]):([0-5]?[0-9])[.,]([0-9]{1,3})")

    private fun timeOf(text: String): Long? {
        val (hours, minutes, seconds, rest) = TIME.matchEntire(text.take(LONGEST_TIME))?.destructured ?: return null
        return (hours.ifEmpty { "0" }.toLong() * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000 + rest.padEnd(3, '0').toLong()
    }

    /**
     * YouTube's automatic captions roll: each cue begins with the lines that were on the screen before it. They go when the cue
     * follows at once on the last one that was kept. Each line of the cue before counts once, so a word said twice stays twice.
     */
    private fun withoutRepeats(cues: List<Cue>): List<Cue> {
        var before = emptyList<String>()
        var lastEnd: Long? = null
        return cues.mapNotNull { cue ->
            val follows = lastEnd?.let { cue.startMs - it in -FOLLOWS_MS..FOLLOWS_MS } == true
            val new = if (follows) {
                val seen = before.toMutableList()
                cue.lines.dropWhile { seen.remove(it) }
            } else {
                cue.lines
            }
            before = cue.lines
            if (new.isEmpty()) return@mapNotNull null
            lastEnd = cue.endMs
            Cue(cue.startMs, cue.endMs, new)
        }
    }

    /** Without tags and with real characters: `<i>salt &amp; oil</i>` is "salt & oil", and "2 < 3" stays. */
    private fun plain(line: String): String {
        if ('<' !in line && '&' !in line && '{' !in line) return line
        val out = StringBuilder(line.length)
        var i = 0
        var closes = true                                               // false once there is no '>' ahead, so nobody looks twice
        while (i < line.length) {
            val char = line[i]
            if (char == '<' && closes && startsTag(line, i + 1)) {
                val end = line.indexOf('>', i + 1)
                if (end >= 0) {
                    i = end + 1
                    continue
                }
                closes = false
            }
            if (char == '{' && line.startsWith("{\\", i)) {             // a place on the screen: {\an8}
                val end = line.indexNear('}', i, LONGEST_PLACE)
                if (end != null) {
                    i = end + 1
                    continue
                }
            }
            if (char == '&') {
                val end = line.indexNear(';', i, LONGEST_ENTITY)
                val real = end?.let { entity(line.substring(i + 1, it)) }
                if (end != null && real != null) {
                    out.append(real)
                    i = end + 1
                    continue
                }
            }
            out.append(char)
            i++
        }
        return out.toString()
    }

    private fun startsTag(line: String, at: Int): Boolean {
        val char = line.getOrNull(at) ?: return false
        return char == '/' || char in 'a'..'z' || char in 'A'..'Z' || char.isDigit() && line.indexNear(':', at, 4) != null
    }

    /** Looks no further than [within], or a line full of openings would take for ever. */
    private fun String.indexNear(char: Char, from: Int, within: Int): Int? = (from..minOf(from + within, lastIndex)).firstOrNull { this[it] == char }

    private fun entity(name: String): String? = when (name) {
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "quot" -> "\""
        "apos" -> "'"
        "nbsp" -> " "
        "lrm" -> "\u200E"
        "rlm" -> "\u200F"
        else -> {
            val code = if (name.startsWith("#x") || name.startsWith("#X")) name.drop(2).toIntOrNull(16) else if (name.startsWith("#")) name.drop(1).toIntOrNull() else null
            code?.takeIf { it in 1..0x10FFFF && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }
        }
    }

    private val WORD_TIME = Regex("<[0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]{3}>")
    private const val FOLLOWS_MS = 50L
    private const val LONGEST_MS = 1_000L * 3600 * 1000
    private const val LONGEST_TIME = 32
    private const val LONGEST_ENTITY = 10
    private const val LONGEST_PLACE = 200
}
