package app.cliptiffin.transcript

import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Text that the owner pastes or picks (TRD section 9.4). Everything wrong with it is BAD_FILE. */
object TranscriptImporter {
    const val MOST_BYTES = 2_000_000

    /** Reads no more than it may, whatever size the other app claims. Blocks; the caller closes [input]. */
    fun read(input: InputStream, fileName: String?): Outcome<List<Segment>> {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(1 shl 16)
        try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                bytes.write(buffer, 0, count)
                if (bytes.size() > MOST_BYTES) return bad()
            }
        } catch (_: IOException) {
            return bad()
        }
        val text = try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
        } catch (_: CharacterCodingException) {
            return bad()
        }
        return parse(text, fileName)
    }

    /** [fileName] is null for pasted text. Captions are recognised by what is in them, also in a .txt file. */
    fun parse(content: String, fileName: String?): Outcome<List<Segment>> {
        if (content.length > MOST_BYTES) return bad()
        val text = content.removePrefix("\uFEFF")
        if (text.any { it.isISOControl() && it !in ALLOWED }) return bad()
        val kind = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        val found = when (kind) {
            "srt", "vtt" -> CaptionParser.parse(text, kind, automatic = false)
            "", "txt" -> (if (looksLikeCaptions(text)) CaptionParser.parse(text, "vtt", automatic = false) else emptyList()).ifEmpty { lines(text) }
            else -> emptyList()
        }
        return if (found.isEmpty() || found.size >= MOST_LINES) bad() else Outcome.Ok(found)
    }

    /** The first lines are "WEBVTT", or a number and a time with an arrow. */
    private fun looksLikeCaptions(text: String): Boolean = text.lineSequence().take(20).filter { it.isNotBlank() }.take(3)
        .any { it.startsWith("WEBVTT") || CaptionParser.timesOf(it) != null }

    // [0-9] and not \d: on a phone \d takes the digits of every script.
    private val TIME = Regex("^(\\[)?([0-9]{1,3}):([0-9]{2})(?::([0-9]{2}))?(\\])?(?=\\s|$)")

    /** One segment for each line that isn't empty. A time that stands alone belongs to the next line. */
    private fun lines(text: String): List<Segment> {
        val found = mutableListOf<Segment>()
        var waiting = -1L
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val (time, rest) = split(line)
            if (time >= 0 && rest.isEmpty()) {
                waiting = time
                continue
            }
            found += Segment(if (time >= 0) time else waiting, -1, rest)
            waiting = -1
        }
        // A line ends where the next one begins, as far as anybody knows.
        for (i in found.size - 2 downTo 0) {
            val next = found[i + 1].startMs
            if (found[i].startMs in 0 until next) found[i] = found[i].copy(endMs = next)
        }
        return tidied(found)
    }

    private fun split(line: String): Pair<Long, String> {
        val match = TIME.find(line.take(LONGEST_TIME)) ?: return -1L to line
        val (open, first, second, third, close) = match.destructured
        if (open.isEmpty() != close.isEmpty()) return -1L to line
        val numbers = listOf(first, second, third).filter { it.isNotEmpty() }.map { it.toLong() }
        if (numbers.drop(1).any { it > 59 }) return -1L to line
        return numbers.fold(0L) { sum, number -> sum * 60 + number } * 1000 to line.substring(match.value.length).trim()
    }

    private fun bad() = Outcome.Err(AppError(ErrorCode.BAD_FILE))

    private val ALLOWED = setOf('\t', '\n', '\r', '\u000B', '\u000C', '\u0085')
    private const val LONGEST_TIME = 16
}
