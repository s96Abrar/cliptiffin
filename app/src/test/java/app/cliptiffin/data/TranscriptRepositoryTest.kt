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
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranscriptRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private lateinit var repo: TranscriptRepository

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "transcripts.db")
        repo = TranscriptRepository(db, FakeClock(time = 1_000))
    }

    @After
    fun close() {
        db.close()
    }

    private fun count(sql: String): Int = db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }

    private suspend fun clip(key: String): Long {
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = "yt:$key", platform = Platform.YOUTUBE, canonicalUrl = "https://www.youtube.com/watch?v=$key",
                originalUrl = "https://youtu.be/$key", needsResolve = false, savedAt = 0,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
        return id
    }

    @Test
    fun `TC-SRCH-4 replacing a transcript leaves nothing`() = runTest {
        val clipId = clip("a")
        repo.replace(clipId, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1_000, "old words here"), Segment(1_000, 2_000, "second")))
        repo.replace(clipId, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1_000, "new words")))

        assertThat(count("SELECT COUNT(*) FROM transcript")).isEqualTo(1)
        assertThat(count("SELECT COUNT(*) FROM transcript_segment")).isEqualTo(1)
        assertThat(db.search().matches("\"old*\"")).isEmpty()
        assertThat(db.search().matches("\"new*\"")).hasSize(1)
    }

    @Test
    fun `DATA-4 clip already gone`() = runTest {
        repo.replace(999L, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1_000, "text")))
        assertThat(count("SELECT COUNT(*) FROM transcript")).isEqualTo(0)
        assertThat(count("SELECT COUNT(*) FROM transcript_segment")).isEqualTo(0)
    }
}
