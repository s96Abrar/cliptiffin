package app.cliptiffin.transcript

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Test

/** What leaves the app as a file, and what comes in as one. */
class TranscriptFilesTest {
    private val manual = expectedLines("captions-manual.expected.json")
    private fun parsed(content: String, name: String? = null) = (TranscriptImporter.parse(content, name) as? Outcome.Ok)?.value
    private fun Outcome<*>.isBad() = (this as? Outcome.Err)?.error?.code == ErrorCode.BAD_FILE

    @Test
    fun `TC-EXP-1 txt and srt, and srt comes back the same`() {
        assertThat(TranscriptExporter.toTxt(manual, withTimes = true)).isEqualTo("[0:00] প্রথমে চাল ধুয়ে নিন\n[0:01] Then soak it for ten minutes\n[0:04] Again\n[0:09] Again")
        assertThat(TranscriptExporter.toTxt(manual, withTimes = false)).isEqualTo("প্রথমে চাল ধুয়ে নিন\nThen soak it for ten minutes\nAgain\nAgain")
        assertThat(TranscriptExporter.toSrt(manual)).isEqualTo(fixture("captions-manual.srt").replace("<i>Then soak it</i>\nfor", "Then soak it for").trimEnd() + "\n")
        for (name in listOf("captions-manual", "captions-repeated", "captions-auto", "captions-rolling")) {
            val lines = expectedLines("$name.expected.json")
            assertWithMessage(name).that(CaptionParser.parse(TranscriptExporter.toSrt(lines), "srt", automatic = false)).isEqualTo(lines)
        }
        assertThat(TranscriptExporter.toSrt(emptyList())).isEmpty()
    }

    @Test
    fun `TC-EXP-1 long clips, unknown times and an arrow in the text`() {
        val lines = listOf(Segment(3_723_004, -1, "a --> b"), Segment(-1, -1, "no time\nhere"), Segment(3_800_000, 0, "2"))
        assertThat(TranscriptExporter.toTxt(lines, withTimes = true)).startsWith("[1:02:03] a --> b\nno time")
        assertThat(TranscriptExporter.toSrt(lines)).isEqualTo(
            "1\n01:02:03,004 --> 01:03:20,000\na -> b\n\n2\n01:03:20,000 --> 01:03:21,000\nno time here\n\n3\n01:03:20,000 --> 01:03:21,000\n2\n",
        )
        assertThat(TranscriptExporter.toSrt(listOf(Segment(-1, -1, "a"), Segment(-1, -1, "b")))).isEqualTo("1\n00:00:00,000 --> 00:00:01,000\na\n\n2\n00:00:01,000 --> 00:00:02,000\nb\n")
    }

    @Test
    fun `the numbers are the same on a phone in Bangla or Arabic`() {
        val before = Locale.getDefault()
        try {
            for (tag in listOf("bn-BD-u-nu-beng", "ar-EG-u-nu-arab")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertThat(TranscriptExporter.toSrt(manual)).contains("00:00:01,500 --> 00:00:04,000")
                assertThat(TranscriptExporter.toTxt(manual, withTimes = true)).contains("[0:04] Again")
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `TC-IMP-1 every row of import-cases`() {
        for (row in Json.parseToJsonElement(fixture("import-cases.json")).jsonArray.map { it.jsonObject }) {
            val name = row.getValue("name").jsonPrimitive.content
            val answer = TranscriptImporter.parse(row.getValue("content").jsonPrimitive.content, row["file"]?.jsonPrimitive?.contentOrNull)
            val error = row["error"]?.jsonPrimitive?.content
            if (error != null) {
                assertWithMessage(name).that((answer as Outcome.Err).error.code.name).isEqualTo(error)
            } else {
                val expected = row.getValue("expected").jsonArray.map { it.jsonArray[0].jsonPrimitive.long to it.jsonArray[1].jsonPrimitive.content }
                assertWithMessage(name).that((answer as Outcome.Ok).value.map { it.startMs to it.text }).isEqualTo(expected)
            }
        }
    }

    @Test
    fun `TC-IMP-1 our own txt comes back with its times, pasted captions are understood`() {
        assertThat(parsed(TranscriptExporter.toTxt(manual, withTimes = true))!!.map { it.startMs to it.text }).isEqualTo(manual.map { it.startMs / 1000 * 1000 to it.text })
        assertThat(parsed("[0:05] a\n[0:09] b")).containsExactly(Segment(5000, 9000, "a"), Segment(9000, -1, "b")).inOrder()
        assertThat(parsed(fixture("captions-repeated.srt"))).isEqualTo(expectedLines("captions-repeated.expected.json"))
        assertThat(parsed(fixture("captions-repeated.srt"), "a.TXT")).isEqualTo(expectedLines("captions-repeated.expected.json"))
        assertThat(parsed("[0:05 Hello")).containsExactly(Segment(-1, -1, "[0:05 Hello"))
        assertThat(parsed("0:05Hello")).containsExactly(Segment(-1, -1, "0:05Hello"))
        // Digits of another script are text. A phone's \d would take them for a time.
        assertThat(parsed("০:০৫ চাল")).containsExactly(Segment(-1, -1, "০:০৫ চাল"))
    }

    @Test
    fun `TC-IMP-2 too big, not UTF-8, another kind, or gone while it is read`() {
        fun read(bytes: ByteArray, name: String? = "a.txt") = TranscriptImporter.read(bytes.inputStream(), name)
        assertThat((read("চাল\n".toByteArray()) as Outcome.Ok).value.single().text).isEqualTo("চাল")
        assertThat(read(ByteArray(TranscriptImporter.MOST_BYTES + 1) { 'a'.code.toByte() }).isBad()).isTrue()
        assertThat(read(ByteArray(TranscriptImporter.MOST_BYTES) { 'a'.code.toByte() }).isBad()).isFalse()
        assertThat(read("café".toByteArray(Charsets.ISO_8859_1)).isBad()).isTrue()
        assertThat(read("text".toByteArray(Charsets.UTF_16)).isBad()).isTrue()
        assertThat(read("words".toByteArray(), "a.pdf").isBad()).isTrue()
        assertThat(read("just words".toByteArray(), "a.srt").isBad()).isTrue()
        val endless = object : InputStream() {
            var given = 0L
            override fun read() = 'a'.code.also { given++ }
            override fun read(b: ByteArray, off: Int, len: Int) = len.also { b.fill('a'.code.toByte(), off, off + len); given += len }
        }
        assertThat(TranscriptImporter.read(endless, null).isBad()).isTrue()
        assertThat(endless.given).isLessThan(3_000_000L)
        val gone = object : InputStream() { override fun read(): Int = throw IOException("the card is out") }
        assertThat(TranscriptImporter.read(gone, null).isBad()).isTrue()
        assertThat(TranscriptImporter.parse("a\n".repeat(MOST_LINES + 1), null).isBad()).isTrue()
    }
}
