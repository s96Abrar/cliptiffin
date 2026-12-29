package app.cliptiffin.transcript

import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Test

@Serializable data class Line(val startMs: Long, val endMs: Long, val text: String)

fun expectedLines(name: String): List<Segment> = Json.decodeFromString<List<Line>>(fixture(name)).map { Segment(it.startMs, it.endMs, it.text) }

class CaptionParserTest {
    private fun parse(content: String, extension: String = "vtt", automatic: Boolean = false) = CaptionParser.parse(content, extension, automatic)
    private fun texts(content: String, extension: String = "srt", automatic: Boolean = false) = parse(content, extension, automatic).map { it.text }
    private fun cue(text: String) = "1\n00:00:01,000 --> 00:00:02,000\n$text\n"

    @Test
    fun `TC-CAP-1 every caption fixture`() {
        val cases = listOf(
            Triple("captions-auto", "json3", true), Triple("captions-rolling", "vtt", true),
            Triple("captions-manual", "srt", false), Triple("captions-repeated", "srt", false),
        )
        for ((name, extension, automatic) in cases) {
            assertWithMessage(name).that(parse(fixture("$name.$extension"), extension, automatic)).isEqualTo(expectedLines("$name.expected.json"))
        }
        // The word times alone give a rolling file away.
        assertThat(parse(fixture("captions-rolling.vtt"))).isEqualTo(expectedLines("captions-rolling.expected.json"))
        val windows = fixture("captions-manual.srt").replace("\n", "\r\n")
        assertThat(parse("\uFEFF$windows", "SRT")).isEqualTo(expectedLines("captions-manual.expected.json"))
    }

    @Test
    fun `a word that is sung twice stays, only what rolled goes`() {
        val rolling = """
            WEBVTT

            00:00:00.000 --> 00:00:02.000
            la<00:00:00.500><c> la</c>

            00:00:02.000 --> 00:00:04.000
            la la
            la<00:00:02.500><c> la</c>

            00:00:09.000 --> 00:00:10.000
            la la
        """.trimIndent()
        assertThat(parse(rolling, automatic = true)).containsExactly(Segment(0, 2000, "la la"), Segment(2000, 4000, "la la"), Segment(9000, 10000, "la la")).inOrder()
    }

    @Test
    fun `TC-CAP-2 broken, empty or of another kind gives nothing`() {
        val good = fixture("captions-rolling.vtt")
        val cases = listOf(
            fixture("captions-corrupt.vtt") to "vtt", "" to "vtt", "" to "json3", "WEBVTT" to "vtt", good to "json3", good to "ttml", good to "",
            fixture("captions-auto.json3") to "vtt", "{" to "json3", "[]" to "json3", "null" to "json3", "{\"events\":null}" to "json3", "{\"events\":[null]}" to "json3",
            "{\"events\":[{\"tStartMs\":\"x\",\"segs\":[{\"utf8\":\"a\"}]}]}" to "json3", "{\"events\":[{\"tStartMs\":-5,\"segs\":[{\"utf8\":\"a\"}]}]}" to "json3",
            "\u0000\u0001\u0002" to "srt", "<html><body>Sign in</body></html>" to "vtt",
        )
        for ((content, extension) in cases) assertWithMessage(content.take(40) + extension).that(parse(content, extension, automatic = true)).isEmpty()
    }

    @Test
    fun `tags, signs and places`() {
        assertThat(texts(cue("{\\an8}<font color=\"#fff\">Salt</font> &amp; <b>oil</b>"))).containsExactly("Salt & oil")
        assertThat(texts(cue("2 < 3 and <3"))).containsExactly("2 < 3 and <3")
        assertThat(texts(cue("I &lt;i&gt; &amp;amp; &#39;x&#x27; &#0; &#xD800; &nothing; &"))).containsExactly("I <i> &amp; 'x' &#0; &#xD800; &nothing; &")
        assertThat(texts(cue("<v Rina>আসুন\u200Cসবাই\u0007</v>"))).containsExactly("আসুন\u200Cসবাই")
        assertThat(texts(cue("<b never closed"))).containsExactly("<b never closed")
    }

    @Test
    fun `times in every shape, and files without empty lines`() {
        assertThat(parse("WEBVTT\n\n01:02.5 --> 01:03.250 line:0\nA", "vtt")).containsExactly(Segment(62_500, 63_250, "A"))
        assertThat(parse("1\n00:00:01,000 --> 00:00:02,000\nA\n2\n100:00:03,000 --> 100:00:02,000\nB", "srt"))
            .containsExactly(Segment(1000, 2000, "A"), Segment(360_003_000, 360_003_000, "B")).inOrder()
        assertThat(texts("1\n00:00:01,000 --> 00:61:02,000\nA")).isEmpty()
    }

    @Test
    fun `no file takes for ever, and no line is endless`() {
        val size = 2_000_000
        val hostile = listOf("<", "<a", "&", "{\\", "<1", "-->", "&#", " ", "0", "a").map { cue(it.repeat(size / it.length)) } +
            ("00:00:01,000 --> 00:00:02,000\nx\n".repeat(60_000))
        val nested = "{\"events\":[],\"x\":" + "[".repeat(200_000) + "]".repeat(200_000) + "}"
        val took = measureTime {
            for (content in hostile) {
                val lines = parse(content, "srt", automatic = true)
                assertThat(lines.size).isAtMost(MOST_LINES)
                assertThat(lines.maxOfOrNull { it.text.length } ?: 0).isAtMost(LONGEST_LINE)
            }
            parse(nested, "json3", automatic = true)
        }
        assertThat(took).isLessThan(20.seconds)
    }

    @Test
    fun `a long line is cut between words, and never inside a letter`() {
        val words = List(900) { "word$it" }
        val pieces = texts(cue(words.joinToString(" ")))
        assertThat(pieces.size).isGreaterThan(2)
        assertThat(pieces.joinToString(" ")).isEqualTo(words.joinToString(" "))
        for (letter in listOf("ক্ষি", "\uD83D\uDC4D\uD83C\uDFFD", "مُ")) {
            val cut = texts(cue(letter.repeat(3_000)))
            assertThat(cut.joinToString("")).isEqualTo(letter.repeat(3_000))
            if (letter != "\uD83D\uDC4D\uD83C\uDFFD") assertThat(cut.all { it.startsWith(letter) }).isTrue() else assertThat(cut.none { it[0].isLowSurrogate() }).isTrue()
        }
    }
}
