package app.cliptiffin.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaTarget
import app.cliptiffin.fakes.RecordingQueueScheduler
import app.cliptiffin.fakes.RecordingScheduler
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.transcript.Segment
import app.cliptiffin.watch.WatchEvent
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Cases found by breaking the code on purpose, and by hostile input. */
@RunWith(RobolectricTestRunner::class)
class DataEdgeTest {
    private val mostValues = AtomicInteger()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ClipTiffinDatabase::class.java)
        .setQueryCallback({ _, args -> mostValues.accumulateAndGet(args.size, ::maxOf) }, Runnable::run)
        .build()
    private val clock = FakeClock(time = 1_000_000)
    private val clips = ClipRepository(db, RecordingScheduler(), clock)
    private val gallery = FakeMediaTarget()
    private val media = MediaRepository(db, gallery, FakeMediaTarget(), FakeFreeSpace(), clock)
    private val jobs = JobRepository(db, RecordingQueueScheduler(), { }, clock)
    private val transcripts = TranscriptRepository(db, clock)
    private val search = SearchRepository(db)

    @After
    fun close() = db.close()

    private suspend fun clip() = (clips.save("https://youtu.be/dQw4w9WgXcQ") as SaveResult.Saved).clipId

    private suspend fun job(clipId: Long, state: JobState, outputUri: String? = null, error: ErrorCode? = null, type: JobType = JobType.VIDEO) =
        db.jobs().insert(
            JobEntity(clipId = clipId, type = type, state = state, outputUri = outputUri, errorCode = error, createdAt = 0, updatedAt = 0),
        )

    @Test
    fun `TC-DEL-2 a removed file is deleted, and then its row`() = runTest {
        val id = db.media().insert(
            MediaFileEntity(
                clipId = clip(), kind = MediaKind.VIDEO, uri = "content://fake/a.mp4", inGallery = true, mime = "video/mp4",
                sizeBytes = 1, lastUsedAt = 0, createdAt = 0,
            ),
        )
        media.remove(listOf(id))
        clock.advanceBy(10_000)
        assertThat(gallery.calls).isEmpty()
        assertThat(media.purgeRemoved(clock.now())).isEmpty()
        assertThat(gallery.calls).containsExactly("delete content://fake/a.mp4")
        assertThat(db.media().uriOf(id)).isNull()
        assertThat(db.trash().all()).isEmpty()
    }

    @Test
    fun `TC-SRCH-4 a removed transcript and a deleted clip are not found`() = runTest {
        val id = clip()
        transcripts.replace(id, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "oldtext")))
        transcripts.remove(id)
        assertThat(search.search("oldtext")).isEmpty()

        clips.rename(id, "kept title")
        clips.delete(listOf(id))
        assertThat(search.search("kept")).isEmpty()
    }

    @Test
    fun `TC-SRCH-3 NUL and caret are only characters`() = runTest {
        val id = clip()
        clips.rename(id, "alpha beta")
        for (typed in listOf("al\u0000pha", "\u0000alpha", "alpha\u0000", "^beta")) {
            assertWithMessage(typed).that(search.search(typed).map { it.row.id }).containsExactly(id)
        }
        transcripts.replace(id, null, TranscriptSource.CAPTIONS, listOf(Segment(0, 1, "a\u0000b"), Segment(1, 2, "c"), Segment(2, 3, "gamma")))
        assertThat(search.search("gamma").single().segmentIndex).isEqualTo(2)
    }

    @Test
    fun `TC-JOB-12 only an ended job is retried, only a queued one may use mobile data`() = runTest {
        val id = clip()
        val running = job(id, JobState.RUNNING)
        val failed = job(id, JobState.FAILED, type = JobType.AUDIO)
        jobs.retry(running)
        jobs.useMobileData(failed)
        assertThat(db.jobs().byId(running)!!.state).isEqualTo(JobState.RUNNING)
        assertThat(db.jobs().byId(failed)!!.allowMetered).isFalse()
    }

    @Test
    fun `TC-DEL-1 delete cancels the jobs, and nothing queues them again`() = runTest {
        val id = clip()
        val queued = job(id, JobState.QUEUED)
        val outdated = job(id, JobState.FAILED, error = ErrorCode.EXTRACTOR_OUTDATED, type = JobType.AUDIO)
        clips.delete(listOf(id))
        assertThat(db.jobs().byId(queued)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(jobs.requeueOutdated()).isEqualTo(0)
        jobs.retry(queued)
        jobs.retry(outdated)
        assertThat(db.jobs().activeIds()).isEmpty()
    }

    @Test
    fun `DATA-9 asking again puts the unfinished output in the trash`() = runTest {
        val id = clip()
        job(id, JobState.FAILED, outputUri = "content://fake/half.mp4")
        jobs.enqueue(id, JobType.VIDEO)
        assertThat(db.trash().all()).containsExactly("content://fake/half.mp4")
    }

    /** SQLite before Android 12 takes 999 values. The SQLite of these tests takes far more, so the values are counted. */
    @Test
    fun `TC-SEL-1 no statement gets more than 999 values`() = runTest {
        val ids = (1L..1_200L).toList()
        clips.watch(ids, WatchEvent.OPENED_OUTSIDE)
        clips.delete(ids)
        clips.undoDelete(ids)
        media.remove(ids)
        media.undoRemove(ids)
        assertThat(mostValues.get()).isIn(2..999)
    }
}
