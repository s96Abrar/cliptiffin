package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.transcript.Segment
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.time.TimeSource

/** TC-SET-3: the size named on S-14 is worked out. Here it stands beside the size of a real database. */
@RunWith(RobolectricTestRunner::class)
class TranscriptSizeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `short lines in Latin letters`() = compare("abcdefghijklmnopqrstuvwxyz", clips = 60, lines = 250, words = 7)

    @Test
    fun `long lines in Latin letters`() = compare("abcdefghijklmnopqrstuvwxyz", clips = 40, lines = 120, words = 16)

    @Test
    fun `Bangla, three bytes a letter`() = compare("অআইউএওকখগঘচছজঝটঠডঢণতথদধনপফবভমযরলশষসহ", clips = 60, lines = 250, words = 6)

    /** Within a fifth, which "about" may cover. */
    private fun compare(letters: String, clips: Int, lines: Int, words: Int) = runTest {
        val db = ClipTiffinDatabase.open(context, "size.db")
        try {
            val random = Random(1)
            // Few words often and many seldom, as people speak.
            val known = List(6_000) { String(CharArray(random.nextInt(2, 9)) { letters.random(random) }) }
            fun word() = known[(known.size * Math.pow(random.nextDouble(), 3.0)).toInt()]
            val repository = TranscriptRepository(db, FakeClock(time = 0))
            val ids = List(clips) {
                db.clips().insert(ClipEntity(platform = Platform.YOUTUBE, mediaKey = "$it", originalUrl = "", canonicalUrl = "$it", needsResolve = false, savedAt = 0)).also { id ->
                    db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
                }
            }
            val before = size(db)
            ids.forEach { id ->
                repository.replace(id, "en", TranscriptSource.CAPTIONS, List(lines) { Segment(it * 2_400L, it * 2_400L + 2_400, List(words) { word() }.joinToString(" ")) })
            }
            val real = size(db) - before
            val start = TimeSource.Monotonic.markNow()
            val named = repository.bytes().first()
            println("named $named, real $real, ratio ${named.toDouble() / real}, ${clips * lines} lines in ${start.elapsedNow()}")
            assertWithMessage("named $named, real $real").that(named.toDouble() / real).isWithin(0.2).of(1.0)
        } finally {
            db.close()
        }
    }

    /** Pages that are free again after a merge of the search index are not in use. */
    private fun size(db: ClipTiffinDatabase): Long {
        fun number(name: String) = db.openHelper.writableDatabase.query("PRAGMA $name").use { it.moveToFirst(); it.getLong(0) }
        return (number("page_count") - number("freelist_count")) * number("page_size")
    }
}
