package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TranscriptEntity
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.RecordingScheduler
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000_000)
    private lateinit var repo: ClipRepository

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "library.db")
        repo = ClipRepository(db, RecordingScheduler(), clock)
    }

    @After
    fun close() {
        db.close()
    }

    private suspend fun clip(
        title: String, platform: Platform, savedAt: Long, durationMs: Long?, watch: WatchState = WatchState.NOT_WATCHED,
        lastOpened: Long? = null,
    ): Long {
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = "k:$title", platform = platform, canonicalUrl = "https://www.youtube.com/watch?v=$title",
                originalUrl = "https://youtu.be/$title", needsResolve = false, title = title, savedAt = savedAt,
                durationMs = durationMs, watchState = watch, lastOpenedAt = lastOpened,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, title, "", ""))
        return id
    }

    private suspend fun file(clipId: Long, kind: MediaKind) {
        db.media().insert(
            MediaFileEntity(
                clipId = clipId, kind = kind, uri = "content://fake/$clipId/$kind", inGallery = true, mime = "x",
                sizeBytes = 10, lastUsedAt = 0, createdAt = 0,
            ),
        )
    }

    private suspend fun seed() {
        clip("a", Platform.YOUTUBE, savedAt = 1, durationMs = 180_000)
        clip("b", Platform.FACEBOOK, savedAt = 2, durationMs = null)
        val c = clip("c", Platform.YOUTUBE, savedAt = 3, durationMs = 179_999)
        file(c, MediaKind.AUDIO)
        db.transcripts().insert(TranscriptEntity(clipId = c, source = TranscriptSource.CAPTIONS, createdAt = 0))
        clip("d", Platform.YOUTUBE, savedAt = 3, durationMs = 5, watch = WatchState.WATCHED)
        file(1, MediaKind.VIDEO)
    }

    private suspend fun titles(filter: LibraryFilter): List<String?> = repo.library(filter).first().map { it.title }

    @Test
    fun `TC-LIB-1 filters and sorts`() = runTest {
        seed()
        val all = LibraryTab.ALL
        assertThat(titles(LibraryFilter())).containsExactly("c", "b", "a").inOrder()
        assertThat(titles(LibraryFilter(tab = all))).containsExactly("d", "c", "b", "a").inOrder()
        assertThat(titles(LibraryFilter(tab = all, sort = LibrarySort.OLDEST))).containsExactly("a", "b", "d", "c").inOrder()
        assertThat(titles(LibraryFilter(tab = all, sort = LibrarySort.SHORTEST))).containsExactly("d", "c", "a", "b").inOrder()
        assertThat(titles(LibraryFilter(tab = all, underThreeMinutes = true))).containsExactly("d", "c").inOrder()
        assertThat(titles(LibraryFilter(platform = Platform.FACEBOOK))).containsExactly("b")
        assertThat(titles(LibraryFilter(tab = all, stored = setOf(JobType.VIDEO, JobType.TRANSCRIPT)))).containsExactly("c", "a").inOrder()
        assertThat(titles(LibraryFilter(tab = all, nothingStored = true))).containsExactly("d", "b").inOrder()
        assertThat(titles(LibraryFilter(tab = all, stored = setOf(JobType.VIDEO), nothingStored = true))).containsExactly("d", "b", "a").inOrder()
    }

    @Test
    fun `TC-WCH-6 continue row`() = runTest {
        for (n in 1..5) clip("w$n", Platform.YOUTUBE, savedAt = n.toLong(), durationMs = null, watch = WatchState.WATCHING, lastOpened = n * 10L)
        clip("never", Platform.YOUTUBE, savedAt = 6, durationMs = null, watch = WatchState.WATCHING, lastOpened = null)
        val row = repo.continueRow().first().map { it.title }
        assertThat(row).containsExactly("w5", "w4", "w3", "w2", "w1").inOrder()
    }

    @Test
    fun `TC-JOB-2 a job's stage never redraws the list`() = runTest {
        val clipId = clip("job", Platform.YOUTUBE, savedAt = 1, durationMs = null)
        val jobId = db.jobs().insert(JobEntity(clipId = clipId, type = JobType.VIDEO, state = JobState.QUEUED, createdAt = 0, updatedAt = 0))

        repo.library(LibraryFilter(tab = LibraryTab.ALL)).test {
            assertThat(awaitItem().single().slots.first { it.type == JobType.VIDEO }.status).isEqualTo(app.cliptiffin.data.SlotStatus.QUEUED)

            assertThat(db.jobs().start(jobId, clock.now())).isEqualTo(1)
            assertThat(awaitItem().single().slots.first { it.type == JobType.VIDEO }.status).isEqualTo(app.cliptiffin.data.SlotStatus.WORKING)

            db.openHelper.writableDatabase.execSQL("UPDATE job SET stage = 'DOWNLOADING' WHERE id = $jobId")
            file(clipId, MediaKind.VIDEO)
            assertThat(awaitItem().single().slots.first { it.type == JobType.VIDEO }.status).isEqualTo(app.cliptiffin.data.SlotStatus.STORED)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
