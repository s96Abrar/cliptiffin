package app.cliptiffin.transcript

import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.FoundIn
import app.cliptiffin.data.SearchHit
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.TimeUnit
import org.junit.Test

class HighlightsTest {
    private fun words(text: String, typed: String) = Highlights.ofWords(text, typed).map { text.substring(it) }
    private fun part(text: String, typed: String) = Highlights.ofPart(text, typed).map { text.substring(it) }

    @Test
    fun `TC-SRCH-1 whole words and their beginnings, never the middle`() {
        assertThat(words("Soak the rice. SOAKING takes time, unsoaked", "soak")).containsExactly("Soak", "SOAK").inOrder()
        assertThat(words("Wash the rice, then the pan", "the rice")).containsExactly("the", "rice", "the", "the").inOrder()
        assertThat(words("I don't know, Don Tan", "don't")).containsExactly("don't", "Don T").inOrder()    // what the index finds too
        assertThat(words("nothing here", "rice")).isEmpty()
        for (odd in listOf("", " ", "\"", "*", "-", "'")) assertWithMessage(odd).that(words("a \"b\" * - 'c'", odd)).isEmpty()
    }

    @Test
    fun `TC-SRCH-2 accents and capitals of other scripts`() {
        assertThat(words("Un café, un CAFÉ", "cafe")).containsExactly("café", "CAFÉ").inOrder()
        assertThat(words("cafe\u0301s", "café")).containsExactly("cafe\u0301")
        assertThat(words("МОСКВА", "москва")).containsExactly("МОСКВА")
        assertThat(words("İstanbul", "istan")).containsExactly("İstan")
    }

    @Test
    fun `TC-SRCH-2 a Bangla sign is never parted from its letter`() {
        assertThat(words("চাল ধুয়ে নিন", "চা")).containsExactly("চা")
        assertThat(words("কা কু কে কি", "কি")).containsExactly("কি")
        // ক্ষ is three characters and one shape. The first of them marks it whole.
        assertThat(words("ক্ষমা", "ক")).containsExactly("ক্ষ")
        assertThat(words("কা", "ক")).containsExactly("কা")
        // য় as one character and as two
        assertThat(words("সম\u09AF\u09BC", "সম\u09DF")).containsExactly("সম\u09AF\u09BC")
        assertThat(words("সম\u09DF", "সম\u09AF\u09BC")).containsExactly("সম\u09DF")
        // joiners inside, on either side
        assertThat(words("র\u200D্যাব এলো", "র্যাব")).containsExactly("র\u200D্যাব")
    }

    @Test
    fun `TC-SRCH-2 Arabic with and without its marks`() {
        val pointed = "كِتَابٌ جَدِيد"
        assertThat(words(pointed, "كتاب")).containsExactly("كِتَابٌ")
        assertThat(words("كتاب", "كِتاب")).containsExactly("كتاب")
        assertThat(words("كتـــاب", "كتاب")).containsExactly("كتـــاب")
        assertThat(words("أنا", "انا")).isEmpty()                      // as the index: another letter
        // The first letters of a word end after their own marks.
        assertThat(words(pointed, "كت")).containsExactly("كِتَ")
    }

    @Test
    fun `find looks inside words too`() {
        assertThat(part("Unsoaked, soak", "SOAK")).containsExactly("soak", "soak")
        assertThat(part("a.b.a.b", "a.b")).hasSize(2)
        assertThat(part("aaa", "aa")).containsExactly("aa")
        assertThat(part("\uD83D\uDE00\uD83D\uDE01", "\uD83D\uDE01")).containsExactly("\uD83D\uDE01")
        assertThat(part("x", " ")).isEmpty()
        assertThat(part("", "x")).isEmpty()
    }

    @Test
    fun `every place begins and ends between whole letters`() {
        val texts = listOf("চাল ধুয়ে ক্ষমা র\u200D্যাব", "كِتَابٌ جَدِيد", "क्षत्रिय नमस्ते", "e\u0301e\u0301 \uD83D\uDE00x")
        for (text in texts) for (from in text.indices) for (until in from + 1..text.length) {
            val typed = text.substring(from, until)
            for (place in Highlights.ofPart(text, typed) + Highlights.ofWords(text, typed)) {
                assertWithMessage("$typed in $text").that(belongsToPrevious(text, place.first)).isFalse()
                assertWithMessage("$typed in $text").that(belongsToPrevious(text, place.last + 1)).isFalse()
            }
        }
    }

    private fun hit(index: Int, vararg lines: String) = SearchHit(
        ClipRow(1, Platform.YOUTUBE, null, null, null, null, null, null, null, MetaState.entries.first(), 0, WatchState.NOT_WATCHED, 0, emptyList()),
        FoundIn.TEXT, index, lines.map { Segment(0, 0, it) },
    )

    @Test
    fun `TC-SRCH-1 the match can be seen in what S-08 shows, however long the lines are`() {
        val short = Highlights.around(hit(3, "Wash the rice.", "Then soak it.", "Wait."), "soak")
        assertThat(short.text).isEqualTo("Wash the rice. Then soak it. Wait.")
        assertThat(short.places.map { short.text.substring(it) }).containsExactly("soak")
        assertThat(Highlights.around(hit(0, "Soak it.", "Wait."), "soak").text).isEqualTo("Soak it. Wait.")

        val long = "word ".repeat(300)
        val shown = Highlights.around(hit(3, long, long + "soak " + long, long), "soak")
        assertThat(shown.places.single().first).isLessThan(60)
        assertThat(shown.text.length).isLessThan(320)
        val after = Highlights.around(hit(3, long, "soak", long), "soak")
        assertThat(after.places.single().first).isLessThan(80)
        // Bangla without a single space is cut between letters.
        val dense = "ক্ষ".repeat(300)
        val cut = Highlights.around(hit(0, dense), "ক্ষ").text.removeSuffix("…")
        assertThat(cut.length % 3).isEqualTo(0)
    }

    @Test
    fun `TC-PERF-3 a very long line takes no time`() {
        val line = "ab ".repeat(700_000)
        val start = System.nanoTime()
        Highlights.ofWords(line, "ab zz")
        Highlights.ofPart(line, "zz")
        assertThat(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start)).isLessThan(20)
    }
}
