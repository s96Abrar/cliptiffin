package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaTarget
import app.cliptiffin.fakes.RecordingScheduler
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.transcript.Segment
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000_000)
    private lateinit var clips: ClipRepository
    private lateinit var transcripts: TranscriptRepository
    private lateinit var search: SearchRepository

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "search.db")
        clips = ClipRepository(db, RecordingScheduler(), clock)
        transcripts = TranscriptRepository(db, clock)
        search = SearchRepository(db)
    }

    @After
    fun close() {
        db.close()
    }

    private suspend fun clip(key: String, savedAt: Long = clock.now()): Long {
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = "yt:$key", platform = Platform.YOUTUBE, canonicalUrl = "https://www.youtube.com/watch?v=$key",
                originalUrl = "https://youtu.be/$key", needsResolve = false, savedAt = savedAt,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
        return id
    }

    private fun count(sql: String): Int = db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun `TC-SRCH-1 words and lines`() = runTest {
        val title = clip("t", savedAt = 1)
        clips.rename(title, "Biryani recipe")
        val author = clip("au", savedAt = 2)
        clips.rename(author, "Dal")
        clips.applyBasic(author, BasicDetails(null, "Biryani Kitchen", null))
        val text = clip("tx", savedAt = 3)
        clips.rename(text, "Lunch")
        transcripts.replace(text, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "one"), Segment(1, 2, "two biryani"), Segment(2, 3, "three"), Segment(3, 4, "four")))

        val hits = search.search("biryani")
        assertThat(hits.map { it.foundIn }).containsExactly(FoundIn.TITLE, FoundIn.AUTHOR, FoundIn.TEXT).inOrder()
        assertThat(hits[2].segmentIndex).isEqualTo(1)
        assertThat(hits[2].lines.map { it.text }).containsExactly("one", "two biryani", "three").inOrder()
        assertThat(hits[0].segmentIndex).isNull()
    }

    @Test
    fun `TC-SRCH-1 first line and last line`() = runTest {
        val first = clip("first", savedAt = 1)
        transcripts.replace(first, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "first biryani"), Segment(1, 2, "second")))
        val last = clip("last", savedAt = 2)
        transcripts.replace(last, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "x"), Segment(1, 2, "y"), Segment(2, 3, "last biryani")))

        val hits = search.search("biryani")
        val byClip = hits.associateBy { it.row.id }
        assertThat(byClip.getValue(first).segmentIndex).isEqualTo(0)
        assertThat(byClip.getValue(first).lines.map { it.text }).containsExactly("first biryani", "second").inOrder()
        assertThat(byClip.getValue(last).segmentIndex).isEqualTo(2)
        assertThat(byClip.getValue(last).lines.map { it.text }).containsExactly("y", "last biryani").inOrder()
    }

    @Test
    fun `TC-SRCH-1 a line break inside a line and an empty line each count`() = runTest {
        val broken = clip("broken", savedAt = 1)
        transcripts.replace(broken, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "a"), Segment(1, 2, "two\nbiryani"), Segment(2, 3, "c")))
        val empty = clip("empty", savedAt = 2)
        transcripts.replace(empty, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, ""), Segment(1, 2, "empty before biryani")))

        val byClip = search.search("biryani").associateBy { it.row.id }
        assertThat(byClip.getValue(broken).segmentIndex).isEqualTo(1)
        assertThat(byClip.getValue(broken).lines.map { it.text }).containsExactly("a", "two biryani", "c").inOrder()
        assertThat(byClip.getValue(empty).segmentIndex).isEqualTo(1)
    }

    @Test
    fun `TC-SRCH-2 scripts`() = runTest {
        suspend fun titled(title: String): Long = clip(title.hashCode().toString(), savedAt = 1).also { clips.rename(it, title) }
        val kho = titled("কি খবর")
        val other = titled("কা কু কে")
        assertThat(search.search("কি").map { it.row.id }).containsExactly(kho)
        assertThat(search.search("কি").map { it.row.id }).doesNotContain(other)

        val music = titled("বাংলা গান")
        val split = titled("ব ল")
        assertThat(search.search("বাং").map { it.row.id }).containsExactly(music)
        assertThat(search.search("বাংলা").map { it.row.id }).containsExactly(music)
        assertThat(search.search("বাংলা").map { it.row.id }).doesNotContain(split)

        val cafe = titled("Café visit")
        assertThat(search.search("cafe").map { it.row.id }).containsExactly(cafe)
        assertThat(search.search("café").map { it.row.id }).containsExactly(cafe)

        val arabic = titled("محمد يقرأ")
        assertThat(search.search("محم").map { it.row.id }).containsExactly(arabic)

        val marked = titled("مُحَمَّد الرَّحْمٰن")
        val stretched = titled("كتـــاب أحمد")
        for (typed in listOf("محمد", "مُحَمَّد", "محَمد")) {
            assertWithMessage(typed).that(search.search(typed).map { it.row.id }).containsExactly(arabic, marked)
        }
        assertThat(search.search("الرحمن").map { it.row.id }).containsExactly(marked)
        assertThat(search.search("كتاب").map { it.row.id }).containsExactly(stretched)
        assertThat(search.search("أَحمد").map { it.row.id }).containsExactly(stretched)
        assertThat(search.search("مُ").map { it.row.id }).containsExactly(arabic, marked)
        assertThat(search.search("\u064F\u0640")).isEmpty()              // marks alone are no word

        val spoken = clip("spoken", savedAt = 2)
        transcripts.replace(spoken, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "أَهْلًا"), Segment(1, 2, "السَّلَامُ عَلَيْكُمْ"), Segment(2, 3, "x")))
        val greeting = search.search("السلام").single()
        assertThat(greeting.segmentIndex).isEqualTo(1)
        assertThat(greeting.lines[1].text).isEqualTo("السَّلَامُ عَلَيْكُمْ")     // shown as it was written

        val nukta = clip("nukta", savedAt = 2)
        transcripts.replace(nukta, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "বিরি\u09AF\u09BCানি")))
        assertThat(search.search("বিরি\u09DFা").map { it.row.id }).containsExactly(nukta)

        val pa = titled("পা\u09DCা")
        assertThat(search.search("পা\u09A1\u09BCা").map { it.row.id }).containsExactly(pa)

        val zwj = titled("र्\u200Dय")
        assertThat(search.search("र्य").map { it.row.id }).containsExactly(zwj)
    }

    @Test
    fun `TC-SRCH-3 odd input`() = runTest {
        val tom = clip("tom", savedAt = 1)
        clips.rename(tom, "Tom's OR near -minus C++")
        val blanks = listOf("\"", "*", "-", "'", "()", "   ", "\"\"\"*", "\u0000", "a".repeat(20_000), (1..5_000).joinToString(" ") { "w$it" })
        for (text in blanks) {
            assertWithMessage(text.take(10)).that(search.search(text)).isNotNull()
        }
        assertThat(search.search("\"")).isEmpty()
        assertThat(search.search("\"\"\"*")).isEmpty()
        for (found in listOf("OR", "tom's", "- tom", "c++", "tom\u00A0near")) {
            assertWithMessage(found).that(search.search(found).map { it.row.id }).containsExactly(tom)
        }
    }

    /** A quote or a star inside a word would end the phrase that is built around it. */
    @Test
    fun `TC-SRCH-3 quotes and stars never reach the query`() {
        assertThat(searchWords("say \"tom\" a\"b to*m ^x")).isEqualTo("\"say*\" \"tom*\" \"ab*\" \"tom*\" \" x*\"")
    }

    @Test
    fun `TC-SRCH-4 old words go`() = runTest {
        val id = clip("a", savedAt = 1)
        clips.rename(id, "oldtitle")
        transcripts.replace(id, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "oldtext")))
        assertThat(search.search("oldtext")).hasSize(1)

        transcripts.replace(id, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "newtext")))
        assertThat(search.search("oldtext")).isEmpty()

        clips.rename(id, "newtitle")
        assertThat(search.search("oldtitle")).isEmpty()

        clips.delete(listOf(id))
        clock.advanceBy(10_000)
        clips.purgeDeleted(clock.now())
        assertThat(count("SELECT COUNT(*) FROM clip_fts")).isEqualTo(0)
    }
}
