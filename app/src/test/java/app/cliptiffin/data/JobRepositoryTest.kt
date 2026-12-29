package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.RecordingQueueScheduler
import app.cliptiffin.jobs.EnqueueResult
import app.cliptiffin.jobs.JobCanceller
import app.cliptiffin.jobs.JobRepository
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
class JobRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000)
    private val scheduler = RecordingQueueScheduler()
    private val cancelled = mutableListOf<Long>()
    private lateinit var repo: JobRepository

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "jobs.db")
        repo = JobRepository(db, scheduler, JobCanceller { cancelled += it }, clock)
    }

    @After
    fun close() {
        db.close()
    }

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
    fun `TC-JOB-12 five taps at once`() = runTest(timeout = 60.seconds) {
        val clipId = clip("a")
        val pool = Executors.newFixedThreadPool(8).asCoroutineDispatcher()
        try {
            val answers = (1..5).map { async(pool) { repo.enqueue(clipId, JobType.VIDEO, VideoQuality.BEST) } }.awaitAll()
            assertThat(answers.count { it is EnqueueResult.Added }).isEqualTo(1)
            assertThat(db.jobs().allOfClip(clipId)).hasSize(1)
            assertThat(scheduler.calls.get()).isEqualTo(1)
        } finally {
            pool.close()
        }
    }

    @Test
    fun `TC-JOB-12 asked again after cancel`() = runTest {
        val clipId = clip("a")
        val first = repo.enqueue(clipId, JobType.VIDEO, VideoQuality.P720) as EnqueueResult.Added
        repo.cancel(first.jobId)
        assertThat(cancelled).containsExactly(first.jobId)

        val again = repo.enqueue(clipId, JobType.VIDEO, VideoQuality.BEST)
        assertThat(again).isEqualTo(EnqueueResult.Added(first.jobId))
        val job = db.jobs().byId(first.jobId)!!
        assertThat(job.state).isEqualTo(JobState.QUEUED)
        assertThat(job.quality).isEqualTo(VideoQuality.BEST)
        assertThat(job.attempts).isEqualTo(0)
        assertThat(job.interruptions).isEqualTo(0)
    }

    @Test
    fun `TC-SHR-5 then share is remembered for a job that is on its way, and never taken back`() = runTest {
        val clipId = clip("a")
        val id = (repo.enqueue(clipId, JobType.VIDEO, VideoQuality.P720) as EnqueueResult.Added).jobId
        assertThat(db.jobs().byId(id)!!.thenShare).isFalse()
        db.jobs().start(id, 1)
        assertThat(repo.enqueue(clipId, JobType.VIDEO, thenShare = true)).isEqualTo(EnqueueResult.AlreadyActive(id))
        assertThat(db.jobs().byId(id)!!.thenShare).isTrue()
        assertThat(db.jobs().byId(id)!!.quality).isEqualTo(VideoQuality.P720)
        repo.enqueue(clipId, JobType.VIDEO)
        assertThat(db.jobs().byId(id)!!.thenShare).isTrue()
    }

    @Test
    fun `only a failed job can be taken off the list, and it can be asked for again`() = runTest {
        val clipId = clip("a")
        val id = (repo.enqueue(clipId, JobType.VIDEO, VideoQuality.P720) as EnqueueResult.Added).jobId
        repo.dismiss(id)
        assertThat(db.jobs().byId(id)!!.state).isEqualTo(JobState.QUEUED)

        db.jobs().start(id, 1)
        assertThat(db.jobs().fail(id, ErrorCode.RATE_LIMITED, retryAt = 99, bytesNeeded = null, now = 2)).isEqualTo(1)
        repo.dismiss(id)
        val gone = db.jobs().byId(id)!!
        assertThat(gone.state).isEqualTo(JobState.CANCELLED)
        assertThat(gone.errorCode).isNull()
        assertThat(gone.retryAt).isNull()

        assertThat(repo.enqueue(clipId, JobType.VIDEO, VideoQuality.P720)).isEqualTo(EnqueueResult.Added(id))
    }

    @Test
    fun `TC-JOB-4 cancel wins over finish`() = runTest {
        val clipId = clip("a")
        val id = (repo.enqueue(clipId, JobType.AUDIO) as EnqueueResult.Added).jobId
        assertThat(db.jobs().start(id, 1)).isEqualTo(1)
        assertThat(db.jobs().start(id, 2)).isEqualTo(0)
        assertThat(db.jobs().cancel(id, 3)).isEqualTo(1)
        assertThat(db.jobs().finish(id, 4)).isEqualTo(0)
        assertThat(db.jobs().byId(id)!!.state).isEqualTo(JobState.CANCELLED)
    }

    @Test
    fun `TC-JOB-21 only outdated jobs come back`() = runTest {
        for (key in listOf("a", "b", "c", "d")) {
            val clipId = clip(key)
            val code = if (key == "d") ErrorCode.FORMAT_UNAVAILABLE else ErrorCode.EXTRACTOR_OUTDATED
            db.jobs().insert(
                JobEntity(clipId = clipId, type = JobType.VIDEO, state = JobState.FAILED, errorCode = code, createdAt = 0, updatedAt = 0),
            )
        }
        assertThat(repo.requeueOutdated()).isEqualTo(3)
        assertThat(scheduler.calls.get()).isEqualTo(1)
        assertThat(db.jobs().activeIds()).hasSize(3)
    }

    @Test
    fun `TC-JOB-16 next job`() = runTest {
        suspend fun queued(key: String, created: Long, notBefore: Long, needsMedia: Boolean, allowMetered: Boolean) {
            db.jobs().insert(
                JobEntity(
                    clipId = clip(key), type = JobType.VIDEO, state = JobState.QUEUED, createdAt = created, updatedAt = created,
                    notBefore = notBefore, needsMedia = needsMedia, allowMetered = allowMetered,
                ),
            )
        }
        queued("a", created = 1, notBefore = 10_000, needsMedia = false, allowMetered = false)
        queued("b", created = 2, notBefore = 0, needsMedia = true, allowMetered = false)
        queued("c", created = 3, notBefore = 0, needsMedia = false, allowMetered = false)
        queued("d", created = 4, notBefore = 0, needsMedia = true, allowMetered = true)

        assertThat(db.jobs().nextDue(now = 1_000, unmetered = false, wifiOnly = true)!!.createdAt).isEqualTo(3)
        assertThat(db.jobs().nextDue(now = 1_000, unmetered = true, wifiOnly = true)!!.createdAt).isEqualTo(2)
        assertThat(db.jobs().nextDue(now = 20_000, unmetered = false, wifiOnly = true)!!.createdAt).isEqualTo(1)
    }

    @Test
    fun `DATA-4 nothing is queued for a clip that is gone`() = runTest {
        val result = repo.enqueue(999L, JobType.VIDEO)
        assertThat(result).isEqualTo(EnqueueResult.AlreadyActive(0))
        assertThat(scheduler.calls.get()).isEqualTo(0)
    }

    @Test
    fun `TC-JOB-12 enqueue all skips what is stored and schedules once`() = runTest {
        val stored = clip("a")
        val free = clip("b")
        db.media().insert(
            app.cliptiffin.data.db.MediaFileEntity(
                clipId = stored, kind = MediaKind.VIDEO, uri = "content://fake/a.mp4", inGallery = true, mime = "video/mp4",
                sizeBytes = 1, lastUsedAt = 0, createdAt = 0,
            ),
        )
        assertThat(repo.enqueueAll(listOf(stored, free, free), JobType.VIDEO)).isEqualTo(1)
        assertThat(scheduler.calls.get()).isEqualTo(1)
    }
}
