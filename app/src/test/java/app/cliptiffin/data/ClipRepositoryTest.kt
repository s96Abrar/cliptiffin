package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaTarget
import app.cliptiffin.fakes.RecordingScheduler
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.link.ParsedLink
import app.cliptiffin.transcript.Segment
import app.cliptiffin.watch.WatchEvent
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.seconds

@RunWith(RobolectricTestRunner::class)
class ClipRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000_000)
    private val scheduler = RecordingScheduler()
    private lateinit var repo: ClipRepository
    private val gallery = FakeMediaTarget()
    private val privateFiles = FakeMediaTarget()

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "clips.db")
        repo = ClipRepository(db, scheduler, clock)
    }

    @After
    fun close() {
        db.close()
    }

    private suspend fun insertClip(
        key: String, platform: Platform = Platform.YOUTUBE, needsResolve: Boolean = false, sharedTitle: String? = null,
        savedAt: Long = clock.now(), watch: WatchState = WatchState.NOT_WATCHED, watchedAt: Long? = null,
    ): Long {
        val prefix = if (platform == Platform.YOUTUBE) "yt" else "fb"
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = if (needsResolve) "fbshare:$key" else "$prefix:$key", platform = platform,
                canonicalUrl = if (needsResolve) "https://www.facebook.com/share/r/$key/" else "https://www.youtube.com/watch?v=$key",
                originalUrl = "https://youtu.be/$key", needsResolve = needsResolve, sharedTitle = sharedTitle, savedAt = savedAt,
                watchState = watch, watchedAt = watchedAt,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
        return id
    }

    private suspend fun addFile(clipId: Long, kind: MediaKind, uri: String, hidden: Boolean = false, protected: Boolean = false): Long =
        db.media().insert(
            MediaFileEntity(
                clipId = clipId, kind = kind, uri = uri, inGallery = uri.startsWith("content:"), mime = "x", sizeBytes = 100,
                lastUsedAt = 0, createdAt = 0, deletedAt = if (hidden) clock.now() else null, isProtected = protected,
            ),
        )

    private fun count(sql: String): Int = db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getInt(0) }

    /** An 11-character YouTube id for round [n]. */
    private fun idFor(n: Int) = "rnd%08d".format(n)

    @Test
    fun `TC-SAVE-2 one clip for every form of the link`() = runTest {
        val first = repo.save("https://youtu.be/dQw4w9WgXcQ") as SaveResult.Saved
        clock.advanceBy(5_000)
        val second = repo.save("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s")
        assertThat(second).isEqualTo(SaveResult.AlreadySaved(first.clipId, WatchState.NOT_WATCHED))
        assertThat(db.clips().byId(first.clipId)!!.savedAt).isEqualTo(clock.now())
        assertThat(count("SELECT COUNT(*) FROM clip")).isEqualTo(1)
    }

    @Test
    fun `TC-SAVE-3 twenty at once, 100 rounds`() = runTest(timeout = 60.seconds) {
        val pool = Executors.newFixedThreadPool(8).asCoroutineDispatcher()
        try {
            repeat(100) { round ->
                val results = (1..20).map { async(pool) { repo.save("https://youtu.be/${idFor(round)}") } }.awaitAll()
                assertThat(results.count { it is SaveResult.Saved }).isEqualTo(1)
                assertThat(results.count { it is SaveResult.AlreadySaved }).isEqualTo(19)
            }
        } finally {
            pool.close()
        }
    }

    @Test
    fun `TC-SAVE-9 saved again before the purge`() = runTest {
        val id = (repo.save("https://youtu.be/dQw4w9WgXcQ") as SaveResult.Saved).clipId
        addFile(id, MediaKind.VIDEO, "content://fake/v.mp4")
        db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = id, source = TranscriptSource.CAPTIONS, createdAt = 0))
        repo.delete(listOf(id))
        clock.advanceBy(5_000)
        assertThat(repo.save("https://youtu.be/dQw4w9WgXcQ")).isEqualTo(SaveResult.Saved(id))
        clock.advanceBy(55_000)
        repo.purgeDeleted(clock.now())
        assertThat(db.clips().isThere(id)).isTrue()
        assertThat(db.media().allOfClip(id)).hasSize(1)
        assertThat(db.transcripts().idOfClip(id)).isNotNull()
        assertThat(db.trash().all()).isEmpty()
    }

    @Test
    fun `TC-SAVE-10 save and purge at once, 100 rounds`() = runTest(timeout = 60.seconds) {
        val pool = Executors.newFixedThreadPool(8).asCoroutineDispatcher()
        try {
            repeat(100) { round ->
                val key = idFor(round)
                val id = repo.save("https://youtu.be/$key")
                val clipId = (id as SaveResult.Saved).clipId
                repo.delete(listOf(clipId))
                clock.advanceBy(10_000)
                val limit = clock.now()
                listOf(
                    async(pool) { repo.save("https://youtu.be/$key") },
                    async(pool) { repo.purgeDeleted(limit) },
                ).awaitAll()
                val row = db.clips().byKey("yt:$key")
                assertThat(row).isNotNull()
                assertThat(row!!.deletedAt).isNull()
            }
        } finally {
            pool.close()
        }
    }

    @Test
    fun `TC-DEL-1 delete and undo`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        val file = addFile(id, MediaKind.VIDEO, "content://fake/a.mp4")
        repo.delete(listOf(id))
        assertThat(repo.clip(id).first()).isNull()
        assertThat(repo.library(LibraryFilter()).first()).isEmpty()

        repo.undoDelete(listOf(id))
        assertThat(repo.clip(id).first()).isNotNull()
        assertThat(db.media().allOfClip(id).single().id).isEqualTo(file)
        assertThat(db.media().allOfClip(id).single().deletedAt).isNull()
    }

    @Test
    fun `TC-DEL-2 purge`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        val other = insertClip("bbbbbbbbbbb")
        db.jobs().insert(JobEntity(clipId = id, type = JobType.AUDIO, state = JobState.DONE, createdAt = 0, updatedAt = 0))
        db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = id, source = TranscriptSource.CAPTIONS, createdAt = 0))
        repo.delete(listOf(id))
        val deletedAt = clock.now()

        clock.time = deletedAt + 9_999
        repo.purgeDeleted(clock.now())
        assertThat(db.clips().byId(id)).isNotNull()

        clock.time = deletedAt + 10_000
        repo.purgeDeleted(clock.now())
        assertThat(db.clips().byId(id)).isNull()
        assertThat(db.jobs().allOfClip(id)).isEmpty()
        assertThat(db.transcripts().idOfClip(id)).isNull()
        assertThat(count("SELECT COUNT(*) FROM clip_fts WHERE rowid = $id")).isEqualTo(0)
        assertThat(db.clips().byId(other)).isNotNull()
    }

    @Test
    fun `TC-DEL-3 killed between purge and deleting`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        addFile(id, MediaKind.VIDEO, "content://fake/v.mp4")
        addFile(id, MediaKind.AUDIO, "file:///fake/a.m4a")
        db.clips().applyThumbnail(id, "thumbs/$id.jpg", 10, 10, 0)
        db.jobs().insert(
            JobEntity(clipId = id, type = JobType.VIDEO, state = JobState.FAILED, outputUri = "file:///fake/partial", createdAt = 0, updatedAt = 0),
        )
        repo.delete(listOf(id))
        clock.advanceBy(10_000)
        repo.purgeDeleted(clock.now())

        assertThat(db.trash().all()).containsExactly(
            "content://fake/v.mp4", "file:///fake/a.m4a", "file:///fake/partial", "thumbs/$id.jpg", "export/$id",
        )
        val media = MediaRepository(db, gallery, privateFiles, FakeFreeSpace(), clock)
        assertThat(media.emptyTrash()).isEmpty()
        assertThat(db.trash().all()).isEmpty()
    }

    @Test
    fun `TC-RES-5 the older clip is resolved already`() = runTest {
        val older = insertClip("fbolder", platform = Platform.FACEBOOK, savedAt = 100)
        db.clips().resolved(older, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729")
        addFile(older, MediaKind.VIDEO, "file:///fake/older.mp4")
        db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = older, source = TranscriptSource.CAPTIONS, createdAt = 0))

        val newer = insertClip("tok123", platform = Platform.FACEBOOK, needsResolve = true, sharedTitle = "words", savedAt = 200,
            watch = WatchState.WATCHED, watchedAt = 150)
        addFile(newer, MediaKind.VIDEO, "file:///fake/newer.mp4")
        addFile(newer, MediaKind.AUDIO, "file:///fake/newer.m4a")
        db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = newer, source = TranscriptSource.CAPTIONS, createdAt = 0))
        db.jobs().insert(JobEntity(clipId = newer, type = JobType.AUDIO, state = JobState.QUEUED, createdAt = 0, updatedAt = 0))

        val remains = repo.applyResolved(newer, ParsedLink(Platform.FACEBOOK, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729", "https://www.facebook.com/share/r/tok123/", false))

        assertThat(remains).isEqualTo(older)
        assertThat(db.clips().byId(newer)).isNull()
        val kept = db.clips().byId(older)!!
        assertThat(kept.sharedTitle).isEqualTo("words")
        assertThat(kept.savedAt).isEqualTo(200)
        assertThat(kept.watchState).isEqualTo(WatchState.WATCHED)
        assertThat(kept.watchedAt).isEqualTo(150)
        assertThat(db.media().allOfClip(older).map { it.kind to it.uri }).containsExactly(
            MediaKind.VIDEO to "file:///fake/older.mp4", MediaKind.AUDIO to "file:///fake/newer.m4a",
        )
        assertThat(db.jobs().allOfClip(older).map { it.type }).containsExactly(JobType.AUDIO)
        assertThat(db.trash().all()).containsExactly("file:///fake/newer.mp4", "export/$newer")
    }

    @Test
    fun `TC-RES-5 the older file and ended job stay when the newer one is waiting`() = runTest {
        val older = insertClip("fbolder", platform = Platform.FACEBOOK, savedAt = 100)
        db.clips().resolved(older, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729")
        addFile(older, MediaKind.VIDEO, "file:///fake/old.mp4")
        val doneJob = db.jobs().insert(JobEntity(clipId = older, type = JobType.VIDEO, state = JobState.DONE, createdAt = 0, updatedAt = 0))

        val newer = insertClip("tok123", platform = Platform.FACEBOOK, needsResolve = true, savedAt = 200)
        addFile(newer, MediaKind.VIDEO, "file:///fake/new.mp4")
        db.jobs().insert(
            JobEntity(clipId = newer, type = JobType.VIDEO, state = JobState.QUEUED, outputUri = "file:///fake/waiting.part", createdAt = 0, updatedAt = 0),
        )

        repo.applyResolved(newer, ParsedLink(Platform.FACEBOOK, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729", "https://www.facebook.com/share/r/tok123/", false))

        assertThat(db.media().allOfClip(older).map { it.uri }).containsExactly("file:///fake/old.mp4")
        val jobs = db.jobs().allOfClip(older)
        assertThat(jobs.map { it.id }).containsExactly(doneJob)
        assertThat(jobs.single().state).isEqualTo(JobState.DONE)
        assertThat(db.trash().all()).containsExactly("file:///fake/new.mp4", "file:///fake/waiting.part", "export/$newer")
    }

    @Test
    fun `TC-RES-5 the older text stays against a waiting transcript job`() = runTest {
        val older = insertClip("fbolder", platform = Platform.FACEBOOK, savedAt = 100)
        db.clips().resolved(older, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729")
        db.jobs().insert(JobEntity(clipId = older, type = JobType.TRANSCRIPT, state = JobState.FAILED, createdAt = 0, updatedAt = 0))

        val newer = insertClip("tok123", platform = Platform.FACEBOOK, needsResolve = true, savedAt = 200)
        db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = newer, source = TranscriptSource.CAPTIONS, createdAt = 0))
        val waiting = db.jobs().insert(JobEntity(clipId = newer, type = JobType.TRANSCRIPT, state = JobState.QUEUED, createdAt = 0, updatedAt = 0))

        repo.applyResolved(newer, ParsedLink(Platform.FACEBOOK, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729", "https://www.facebook.com/share/r/tok123/", false))

        assertThat(db.transcripts().idOfClip(older)).isNotNull()
        val jobs = db.jobs().allOfClip(older)
        assertThat(jobs.map { it.id }).containsExactly(waiting)
        assertThat(jobs.single().state).isEqualTo(JobState.QUEUED)
    }

    @Test
    fun `TC-RES-5 the older clip is the share link`() = runTest {
        val share = insertClip("tok123", platform = Platform.FACEBOOK, needsResolve = true, savedAt = 100)
        val hiddenVideo = addFile(share, MediaKind.VIDEO, "file:///fake/old.mp4", hidden = true)
        db.jobs().insert(JobEntity(clipId = share, type = JobType.VIDEO, state = JobState.FAILED, outputUri = "file:///fake/part", createdAt = 0, updatedAt = 0))

        val newer = insertClip("fbnew", platform = Platform.FACEBOOK, savedAt = 200)
        db.clips().resolved(newer, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729")
        addFile(newer, MediaKind.VIDEO, "file:///fake/new.mp4")
        db.jobs().insert(JobEntity(clipId = newer, type = JobType.VIDEO, state = JobState.QUEUED, createdAt = 0, updatedAt = 0))
        val newerText = db.transcripts().insert(app.cliptiffin.data.db.TranscriptEntity(clipId = newer, source = TranscriptSource.CAPTIONS, createdAt = 0))
        db.transcripts().insertSegments(listOf(app.cliptiffin.data.db.SegmentEntity(transcriptId = newerText, idx = 0, startMs = 0, endMs = 1, text = "hello there")))
        db.clips().updateSearchBody(newer, "hello there")

        val remains = repo.applyResolved(share, ParsedLink(Platform.FACEBOOK, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729", "https://www.facebook.com/share/r/tok123/", false))

        assertThat(remains).isEqualTo(share)
        val kept = db.clips().byId(share)!!
        assertThat(kept.mediaKey).isEqualTo("fb:10153231379946729")
        assertThat(kept.needsResolve).isFalse()
        assertThat(kept.originalUrl).isEqualTo("https://youtu.be/tok123")
        assertThat(db.media().allOfClip(share).single { it.kind == MediaKind.VIDEO }.uri).isEqualTo("file:///fake/new.mp4")
        assertThat(db.media().allOfClip(share).filter { it.id == hiddenVideo }).isEmpty()
        assertThat(db.jobs().allOfClip(share).single().state).isEqualTo(JobState.QUEUED)
        assertThat(db.trash().all()).contains("file:///fake/part")
        assertThat(db.search().matches("\"hello*\"").map { it.clipId }).containsExactly(share)
    }

    @Test
    fun `TC-RES-5 deleted clips`() = runTest {
        val deleted = insertClip("tok123", platform = Platform.FACEBOOK, needsResolve = true)
        repo.delete(listOf(deleted))
        val link = ParsedLink(Platform.FACEBOOK, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729", "x", false)
        assertThat(repo.applyResolved(deleted, link)).isEqualTo(deleted)
        assertThat(db.clips().byId(deleted)!!.mediaKey).isEqualTo("fbshare:tok123")

        val target = insertClip("fbold", platform = Platform.FACEBOOK)
        db.clips().resolved(target, "fb:10153231379946729", "https://www.facebook.com/watch/?v=10153231379946729")
        repo.delete(listOf(target))
        val back = insertClip("fbnew", platform = Platform.FACEBOOK, needsResolve = true)
        assertThat(repo.applyResolved(back, link)).isEqualTo(target)
        assertThat(db.clips().byId(target)!!.deletedAt).isNull()
    }

    @Test
    fun `TC-REN-1 the owner's name stays`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        repo.rename(id, " My\nrice ")
        assertThat(db.clips().byId(id)!!.title).isEqualTo("My rice")

        repo.applyBasic(id, BasicDetails("Site title", "Author", null))
        repo.applyDetails(id, ClipDetails("aaaaaaaaaaa", "Site title", "Author", null, 60_000, null, false, emptyMap()))
        val row = db.clips().byId(id)!!
        assertThat(row.title).isEqualTo("My rice")
        assertThat(row.metaState.name).isEqualTo("OK")
        assertThat(row.author).isEqualTo("Author")
        assertThat(db.search().matches("\"ric*\"").map { it.clipId }).containsExactly(id)
        assertThat(db.search().matches("\"site*\"")).isEmpty()
    }

    @Test
    fun `TC-REN-2 back to the original name`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        repo.rename(id, "Mine")
        val before = scheduler.calls.get()
        repo.rename(id, "  ")
        assertThat(db.clips().byId(id)!!.title).isNull()
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("PENDING")
        assertThat(scheduler.calls.get()).isEqualTo(before + 1)

        val again = scheduler.calls.get()
        repo.rename(id, null)
        assertThat(scheduler.calls.get()).isEqualTo(again)
    }

    @Test
    fun `TC-META-7 tries`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        repo.applyDetailsError(id, ErrorCode.OFFLINE)
        repo.applyDetailsError(id, ErrorCode.OFFLINE)
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("PENDING")
        repo.applyDetailsError(id, ErrorCode.OFFLINE)
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("FAILED")

        repo.retryDetails()
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("FAILED")
        clock.advanceBy(3_600_001)
        repo.retryDetails()
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("PENDING")

        repo.applyDetailsError(id, ErrorCode.LOGIN_REQUIRED)
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("FAILED")
        repo.retryDetails(atOnce = true)
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("FAILED")
        repo.retryDetails(id)
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("PENDING")
    }

    @Test
    fun `a clock set back does not hold the details of a clip back`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        repeat(3) { repo.applyDetailsError(id, ErrorCode.OFFLINE) }
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("FAILED")
        // The last try was made at the old time: the clock is now two hours behind it.
        clock.advanceBy(-7_200_000)
        repo.retryDetails()
        assertThat(db.clips().byId(id)!!.metaState.name).isEqualTo("PENDING")
    }

    @Test
    fun `TC-META-4 clip deleted meanwhile`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        repo.delete(listOf(id))
        repo.applyBasic(id, BasicDetails("New", "Author", null))
        repo.applyDetails(id, ClipDetails("aaaaaaaaaaa", "New", "Author", null, 1, null, false, emptyMap()))
        repo.applyThumbnail(id, "thumbs/$id.jpg", 1, 1, 0)
        repo.applyDetailsError(id, ErrorCode.OFFLINE)
        val row = db.clips().byId(id)!!
        assertThat(row.title).isNull()
        assertThat(row.metaState.name).isEqualTo("PENDING")
        assertThat(row.thumbPath).isNull()
    }

    @Test
    fun `TC-WCH-1 stored state`() = runTest {
        val id = insertClip("aaaaaaaaaaa")
        assertThat(repo.watch(listOf(id), WatchEvent.SET_WATCHED)).containsExactly(id, WatchState.NOT_WATCHED)
        assertThat(db.clips().byId(id)!!.watchedAt).isEqualTo(clock.now())
        repo.watch(listOf(id), WatchEvent.SET_NOT_WATCHED)
        assertThat(db.clips().byId(id)!!.watchedAt).isNull()
        assertThat(db.clips().byId(id)!!.lastOpenedAt).isNull()

        val previous = repo.watch(listOf(id), WatchEvent.OPENED_OUTSIDE)
        assertThat(previous).containsExactly(id, WatchState.NOT_WATCHED)
        assertThat(db.clips().byId(id)!!.lastOpenedAt).isEqualTo(clock.now())

        repo.watch(listOf(id), WatchEvent.FINISHED)
        assertThat(db.clips().byId(id)!!.lastOpenedAt).isEqualTo(clock.now())
        repo.restoreWatch(previous)
        assertThat(db.clips().byId(id)!!.watchState).isEqualTo(WatchState.NOT_WATCHED)
    }

    @Test
    fun `TC-SEL-1 1,200 clips at once`() = runTest(timeout = 120.seconds) {
        val ids = (1..1_200).map { insertClip("c%010d".format(it)) }
        assertThat(repo.watch(ids, WatchEvent.SET_WATCHED)).hasSize(1_200)
        repo.restoreWatch(ids.associateWith { WatchState.NOT_WATCHED })
        repo.delete(ids)
        assertThat(count("SELECT COUNT(*) FROM clip WHERE deleted_at IS NOT NULL")).isEqualTo(1_200)
        clock.advanceBy(10_000)
        repo.purgeDeleted(clock.now())
        assertThat(count("SELECT COUNT(*) FROM clip")).isEqualTo(0)
    }
}
