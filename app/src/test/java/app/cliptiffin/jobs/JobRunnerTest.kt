package app.cliptiffin.jobs

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.fakes.FakeVideoEngine.Companion.failed
import app.cliptiffin.files.JoinedMedia
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.withContext
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JobRunnerTest {

    private fun QueueRig.assertNothingLeft(jobId: Long) {
        assertThat(store.files).isEmpty()
        assertThat(store.pending).isEmpty()
        assertThat(folder(jobId).exists()).isFalse()
        assertThat(runner.progress.value).isEmpty()
    }

    @Test
    fun `TC-JOB-1 three jobs, one at a time and in order`() = queueTest { rig ->
        val ids = (1..3).map { rig.job(rig.clip(it)) }
        val inside = AtomicInteger()
        rig.engine.onDownload = { request, _ ->
            assertThat(inside.incrementAndGet()).isEqualTo(1)
            delay(1_000)
            inside.decrementAndGet()
            rig.fetched(request)
        }

        rig.runner.runEligible()

        assertThat(rig.engine.downloads.map { it.jobId }).containsExactlyElementsIn(ids).inOrder()
        assertThat(ids.map { rig.row(it)!!.state }.toSet()).containsExactly(JobState.DONE)
        assertThat(rig.store.files.keys).containsExactly("content://fake/Clip 1 [aaaaaaaaaa1].mp4", "content://fake/Clip 2 [aaaaaaaaaa2].mp4", "content://fake/Clip 3 [aaaaaaaaaa3].mp4")
        val file = rig.db.media().ofKind(1, MediaKind.VIDEO)!!
        assertThat(listOf(file.mime, file.height, file.durationMs, file.inGallery)).containsExactly("video/mp4", 720, 60_000L, true).inOrder()
        assertThat(ids.map { rig.folder(it).exists() }.toSet()).containsExactly(false)
        assertThat(rig.ended.map { it.jobId to it.error }).containsExactlyElementsIn(ids.map { it to null }).inOrder()
    }

    @Test
    fun `sound only goes to the music folder's kind, private when the gallery is off`() = queueTest { rig ->
        rig.settings.update { it.copy(showInGallery = false) }
        val clip = rig.clip(1)
        rig.job(clip, JobType.AUDIO, null)
        rig.engine.onDownload = { request, _ -> Outcome.Ok(DownloadedMedia(null, File(request.workDir, "audio.140.m4a").apply { writeText("x") })) }
        rig.joiner.onJoin = { Outcome.Ok(JoinedMedia(60_000, null, true)) }

        rig.runner.runEligible()

        val file = rig.db.media().ofKind(clip, MediaKind.AUDIO)!!
        assertThat(listOf(file.mime, file.height, file.inGallery)).containsExactly("audio/mp4", null, false).inOrder()
        assertThat(rig.store.files).isEmpty()
        assertThat(rig.joiner.calls.single().first).isNull()
    }

    @Test
    fun `TC-JOB-2 a hundred progress events cost no list and never go backwards`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        val seen = mutableListOf<Pair<Long, EngineProgress>>()
        val lists = AtomicInteger()
        // The times below are only right when whoever reports and whoever listens both run on the test's own thread. After a real
        // wait, Unconfined goes on on a database thread, and there the test's clock runs ahead of the listener when the computer is busy.
        val onTestThread = StandardTestDispatcher(testScheduler)
        backgroundScope.launch(onTestThread) { rig.runner.progress.collect { all -> all[id]?.let { seen += rig.clock.now() to it } } }
        backgroundScope.launch(rig.dispatchers.default) { rig.clips.library(LibraryFilter()).collect { lists.incrementAndGet() } }
        var listsAtStart = 0
        rig.engine.onDownload = { request, onProgress ->
            onProgress(EngineProgress(null, JobStage.FETCHING))
            onProgress(EngineProgress(0, JobStage.DOWNLOADING))
            // The stage is written once. Wait for that list, then count.
            rig.until("stage written") { rig.row(id)!!.stage == JobStage.DOWNLOADING }
            rig.reallyWait(300)
            listsAtStart = lists.get()
            withContext(onTestThread) {
                for (percent in 1..100) {
                    delay(100)
                    onProgress(EngineProgress(if (percent == 50) 3 else percent, JobStage.DOWNLOADING))
                }
            }
            rig.reallyWait(300)
            assertThat(lists.get()).isEqualTo(listsAtStart)
            rig.fetched(request)
        }

        rig.runner.runEligible()

        val downloading = seen.filter { it.second.stage == JobStage.DOWNLOADING }
        assertThat(downloading.map { it.second.percent }).isInOrder()
        assertThat(downloading.zipWithNext { a, b -> b.first - a.first }.drop(1).min()).isAtLeast(500)
        assertThat(downloading.size).isIn(15..22)
    }

    @Test
    fun `TC-SHR-5 then share, asked for while it runs, is in the news`() = queueTest { rig ->
        val clip = rig.clip(1)
        rig.job(clip)
        rig.engine.onDownload = { request, _ ->
            rig.jobs.enqueue(clip, JobType.VIDEO, thenShare = true)
            rig.fetched(request)
        }
        rig.runner.runEligible()
        assertThat(rig.ended.single().thenShare).isTrue()
        assertThat(rig.ended.single().error).isNull()
    }

    // ---- Stopping ----

    @Test
    fun `TC-JOB-3 cancel anywhere leaves nothing, and the next job runs`() = queueTest { rig ->
        val places = listOf("fetching", "downloading", "updating", "joining", "before create", "after create", "before write", "after write", "before finish")
        places.forEachIndexed { index, place ->
            val clip = rig.clip(index + 1)
            val id = rig.job(clip)
            val there = CompletableDeferred<Unit>()
            suspend fun stopHere(name: String) {
                if (name != place || there.isCompleted) return
                there.complete(Unit)
                awaitCancellation()
            }
            rig.engine.onDownload = { request, onProgress ->
                File(request.workDir, "media.136.mp4.part").writeText("half")
                stopHere("fetching")
                onProgress(EngineProgress(40, JobStage.DOWNLOADING))
                stopHere("downloading")
                if (place == "updating" && !there.isCompleted) failed(ErrorCode.EXTRACTOR_OUTDATED) else rig.fetched(request)
            }
            rig.updater.onUpdate = { stopHere("updating") }
            rig.joiner.onJoin = { stopHere("joining"); Outcome.Ok(JoinedMedia(1, 720, true)) }
            // createPending can't be interrupted, so the cancel arrives there and counts right after it.
            rig.gallery.onStep = { step -> if (step.endsWith("create") && step == place) { rig.jobs.cancel(id); there.complete(Unit) } else stopHere(step) }

            val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
            there.await()
            rig.jobs.cancel(id)
            run.join()

            assertWithMessage(place).that(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
            assertWithMessage(place).that(rig.row(id)!!.outputUri).isNull()
            rig.assertNothingLeft(id)
        }
        assertThat(rig.ended).isEmpty()

        rig.engine.onDownload = { request, _ -> rig.fetched(request) }
        val next = rig.job(rig.clip(9, Platform.FACEBOOK))
        rig.runner.runEligible()
        assertThat(rig.row(next)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `TC-JOB-3 cancelled while it waits, its folder goes too`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        File(rig.workDirs.dirFor(id), "media.136.mp4.part").writeText("half")
        rig.runner.removeLeftovers()
        assertThat(rig.folder(id).exists()).isTrue()

        rig.jobs.cancel(id)
        rig.runner.removeLeftovers()

        assertThat(rig.folder(id).exists()).isFalse()
        rig.runner.runEligible()
        assertThat(rig.engine.downloads).isEmpty()
    }

    @Test
    fun `TC-JOB-4 cancel as it finishes is never done`() = queueTest { rig ->
        val clip = rig.clip(1)
        val id = rig.job(clip)
        // Only the row knows: this is the moment before the last transaction.
        rig.gallery.onStep = { if (it == "after finish") rig.db.jobs().cancel(id, rig.clock.now()) }

        rig.runner.runEligible()

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(rig.db.media().allOfClip(clip)).isEmpty()
        rig.assertNothingLeft(id)
        assertThat(rig.ended).isEmpty()
    }

    @Test
    fun `deleting the clip stops its running download`() = queueTest { rig ->
        val clip = rig.clip(1)
        val id = rig.job(clip)
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { _, _ -> there.complete(Unit); awaitCancellation() }

        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        rig.clips.delete(listOf(clip))
        run.join()

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
        rig.assertNothingLeft(id)
    }

    @Test
    fun `TC-JOB-15 never two downloads, also when the engine is slow to stop`() = queueTest { rig ->
        rig.network.state.value = NetworkState.METERED
        rig.settings.update { it.copy(wifiOnly = false) }
        val first = rig.job(rig.clip(1))
        val second = rig.job(rig.clip(2))
        rig.jobs.useMobileData(second)
        val there = CompletableDeferred<Unit>()
        val inside = AtomicInteger()
        rig.engine.onDownload = { request, _ ->
            assertThat(inside.incrementAndGet()).isEqualTo(1)
            try {
                if (request.jobId == first) {
                    there.complete(Unit)
                    awaitCancellation()
                }
                rig.fetched(request)
            } finally {
                if (request.jobId == first) withContext(NonCancellable) { delay(2_000) }
                inside.decrementAndGet()
            }
        }

        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        rig.settings.update { it.copy(wifiOnly = true) }
        run.join()

        val stopped = rig.row(first)!!
        assertThat(listOf(stopped.state, stopped.attempts, stopped.interruptions)).containsExactly(JobState.QUEUED, 0, 0).inOrder()
        assertThat(rig.row(second)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `Wi-Fi lost in the middle, it waits and goes on with what it has`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { request, _ ->
            val part = File(request.workDir, "media.136.mp4.part")
            if (part.exists()) {
                assertThat(part.readText()).isEqualTo("half")
                rig.fetched(request)
            } else {
                part.writeText("half")
                there.complete(Unit)
                awaitCancellation()
            }
        }

        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        rig.network.state.value = NetworkState.METERED
        run.join()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.QUEUED)
        assertThat(rig.runner.hasDue()).isFalse()

        rig.network.state.value = NetworkState.UNMETERED
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `a lost network doesn't stop a file that is already here`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.joiner.onJoin = {
            rig.network.state.value = NetworkState.OFFLINE
            delay(5_000)
            Outcome.Ok(JoinedMedia(1, 720, true))
        }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `Android stops the worker just after the file is done`() = queueTest { rig ->
        val clip = rig.clip(1)
        rig.job(clip)
        rig.runner.runEligible()
        val id = rig.job(clip)
        rig.ended.clear()
        // Started only below: otherwise it can get to the deleting before this test knows what to cancel.
        val run = launch(rig.dispatchers.io, CoroutineStart.LAZY) { rig.runner.runEligible() }
        // Nothing can be cancelled between the row and the file: the old file is deleted all the same.
        rig.gallery.onStep = { if (it == "before delete") run.cancel() }
        run.join()

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.store.files).hasSize(1)
        assertThat(rig.ended).hasSize(1)
    }

    @Test
    fun `Android stops the worker, the job waits with its folder`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { _, _ -> there.complete(Unit); awaitCancellation() }

        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        run.cancelAndJoin()

        val job = rig.row(id)!!
        assertThat(listOf(job.state, job.attempts, job.interruptions, job.stage)).containsExactly(JobState.QUEUED, 0, 0, null).inOrder()
        assertThat(rig.folder(id).exists()).isTrue()
        assertThat(rig.runner.progress.value).isEmpty()
    }

    // ---- Failures ----

    @Test
    fun `TC-JOB-5 the connection drops three times, then four`() = queueTest { rig ->
        val tries = mutableListOf<Long>()
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { request, _ -> tries += rig.clock.now(); if (tries.size <= 3) failed(ErrorCode.OFFLINE) else rig.fetched(request) }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        assertThat(tries.zipWithNext { a, b -> (b - a) / 1000 }).containsExactly(30L, 60L, 120L).inOrder()

        tries.clear()
        val other = rig.job(rig.clip(2))
        rig.engine.onDownload = { _, _ -> tries += rig.clock.now(); failed(ErrorCode.OFFLINE) }
        rig.runner.runEligible()
        assertThat(tries).hasSize(4)
        assertThat(rig.row(other)!!.let { it.state to it.errorCode }).isEqualTo(JobState.FAILED to ErrorCode.OFFLINE)
        rig.store.files.clear()
        rig.assertNothingLeft(other)
    }

    @Test
    fun `the engine notices a lost network first, and that is no failure`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ ->
            withContext(NonCancellable) { rig.network.state.value = NetworkState.OFFLINE }
            failed(ErrorCode.OFFLINE)
        }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.let { it.state to it.attempts }).isEqualTo(JobState.QUEUED to 0)
    }

    @Test
    fun `TC-JOB-6 and TC-JOB-7 a private video fails once, the next one runs`() = queueTest { rig ->
        val bad = rig.job(rig.clip(1))
        val good = rig.job(rig.clip(2))
        rig.engine.onDownload = { request, _ -> if (request.jobId == bad) failed(ErrorCode.PRIVATE_OR_REMOVED) else rig.fetched(request) }

        rig.runner.runEligible()

        assertThat(rig.engine.downloads.map { it.jobId }).containsExactly(bad, good).inOrder()
        assertThat(rig.row(bad)!!.errorCode).isEqualTo(ErrorCode.PRIVATE_OR_REMOVED)
        assertThat(rig.row(good)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.folder(bad).exists()).isFalse()
        assertThat(rig.ended.map { it.error?.code }).containsExactly(ErrorCode.PRIVATE_OR_REMOVED, null).inOrder()
    }

    @Test
    fun `TC-JOB-16 another job runs during the pause`() = queueTest { rig ->
        val a = rig.job(rig.clip(1))
        val b = rig.job(rig.clip(2))
        val order = mutableListOf<Long>()
        rig.engine.onDownload = { request, _ -> order += request.jobId; if (order.size == 1) failed(ErrorCode.OFFLINE) else rig.fetched(request) }
        rig.runner.runEligible()
        assertThat(order).containsExactly(a, b, a).inOrder()
    }

    @Test
    fun `too many requests can be tried again in an hour, with clean words to copy`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ -> Outcome.Err(AppError(ErrorCode.RATE_LIMITED, detail = "ERROR: <…>")) }
        rig.runner.runEligible()
        val job = rig.row(id)!!
        assertThat(job.retryAt!! - job.updatedAt).isEqualTo(3_600_000)
        assertThat(rig.runner.details.value).containsExactly(id, "ERROR: <…>")

        rig.engine.onDownload = { request, _ -> rig.fetched(request) }
        rig.jobs.retry(id)
        rig.runner.runEligible()
        assertThat(rig.runner.details.value).isEmpty()
    }

    @Test
    fun `an exception with a link in it ends as UNKNOWN without words`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ -> error("https://www.youtube.com/watch?v=secret") }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.errorCode).isEqualTo(ErrorCode.UNKNOWN)
        assertThat(rig.ended.single().error).isEqualTo(AppError(ErrorCode.UNKNOWN))
        assertThat(rig.runner.details.value).isEmpty()
    }

    @Test
    fun `out of memory ends the job and not the queue`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ -> throw OutOfMemoryError() }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.errorCode).isEqualTo(ErrorCode.UNKNOWN)
    }

    @Test
    fun `TC-ENG-3 the site changed, one update and one more try`() = queueTest { rig ->
        val helped = rig.job(rig.clip(1))
        rig.updater.result = EngineUpdateResult.Updated("2026.12.20")
        rig.engine.onDownload = { request, _ -> if (rig.updater.calls.isEmpty()) failed(ErrorCode.EXTRACTOR_OUTDATED) else rig.fetched(request) }
        rig.runner.runEligible()
        assertThat(rig.row(helped)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.updater.calls).containsExactly("update(true)")

        rig.engine.downloads.clear()
        rig.ended.clear()
        rig.engine.onDownload = { _, _ -> failed(ErrorCode.EXTRACTOR_OUTDATED) }
        val not = rig.job(rig.clip(2))
        rig.runner.runEligible()
        assertThat(rig.engine.downloads).hasSize(2)
        assertThat(rig.row(not)!!.let { it.state to it.errorCode }).isEqualTo(JobState.FAILED to ErrorCode.EXTRACTOR_OUTDATED)
        // It goes on by itself, so nobody is told (TC-JOB-22).
        assertThat(rig.ended).isEmpty()
    }

    @Test
    fun `TC-ENG-3 no update without the owner's leave`() = queueTest { rig ->
        rig.settings.update { it.copy(engineAutoUpdate = false) }
        rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ -> failed(ErrorCode.FORMAT_UNAVAILABLE) }
        rig.runner.runEligible()
        assertThat(rig.updater.calls).isEmpty()
        assertThat(rig.engine.downloads).hasSize(2)
    }

    @Test
    fun `TC-JOB-21 a new engine brings back only what waited for it`() = queueTest { rig ->
        val outdated = (1..3).map { rig.job(rig.clip(it)) }
        val other = rig.job(rig.clip(4))
        rig.engine.onDownload = { request, _ -> failed(if (request.jobId == other) ErrorCode.FORMAT_UNAVAILABLE else ErrorCode.EXTRACTOR_OUTDATED) }
        rig.runner.runEligible()

        assertThat(rig.jobs.requeueOutdated()).isEqualTo(3)
        for (id in outdated) assertThat(rig.row(id)!!.let { listOf(it.state, it.engineRetried, it.errorCode) }).containsExactly(JobState.QUEUED, false, null).inOrder()
        assertThat(rig.row(other)!!.state).isEqualTo(JobState.FAILED)

        rig.engine.onDownload = { request, _ -> rig.fetched(request) }
        rig.runner.runEligible()
        assertThat(outdated.map { rig.row(it)!!.state }.toSet()).containsExactly(JobState.DONE)
    }

    // ---- Space and files ----

    @Test
    fun `TC-FILE-3 no space before, during and while joining`() = queueTest { rig ->
        rig.space.bytes = 100_000_000
        val before = rig.job(rig.clip(1, sizesJson = """{"P720":80000000}"""))
        rig.runner.runEligible()
        assertThat(rig.engine.downloads).isEmpty()
        assertThat(rig.row(before)!!.let { it.errorCode to it.bytesNeeded }).isEqualTo(ErrorCode.STORAGE_FULL to 60_000_000L)

        rig.space.bytes = 200_000_000
        val unknownSize = rig.job(rig.clip(2))
        rig.runner.runEligible()
        assertThat(rig.row(unknownSize)!!.bytesNeeded).isEqualTo(100_000_000)

        rig.space.bytes = 400_000_000
        val during = rig.job(rig.clip(3))
        rig.engine.onDownload = { request, _ ->
            File(request.workDir, "media.136.mp4.part").writeText("half")
            rig.space.bytes = 0
            failed(ErrorCode.STORAGE_FULL)
        }
        rig.runner.runEligible()
        assertThat(rig.row(during)!!.let { it.errorCode to it.bytesNeeded }).isEqualTo(ErrorCode.STORAGE_FULL to 300_000_000L)
        rig.assertNothingLeft(during)

        rig.space.bytes = 400_000_000
        val joining = rig.job(rig.clip(4))
        rig.engine.onDownload = { request, _ -> rig.fetched(request) }
        rig.joiner.onJoin = { failed(ErrorCode.STORAGE_FULL) }
        rig.runner.runEligible()
        assertThat(rig.row(joining)!!.errorCode).isEqualTo(ErrorCode.STORAGE_FULL)
        rig.assertNothingLeft(joining)
    }

    @Test
    fun `a disk that fills up in the middle is said so, whatever throws`() = queueTest { rig ->
        rig.space.bytes = 400_000_000
        val id = rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ ->
            rig.space.bytes = 0
            throw java.io.IOException("write failed")
        }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.errorCode).isEqualTo(ErrorCode.STORAGE_FULL)
        rig.assertNothingLeft(id)
    }

    @Test
    fun `what is fetched already counts as space`() = queueTest { rig ->
        val id = rig.job(rig.clip(1, sizesJson = """{"P720":2000}"""))
        val folder = rig.workDirs.dirFor(id)
        File(folder, "quality").writeText("P720")
        File(folder, "media.136.mp4.part").writeBytes(ByteArray(1_500))
        rig.space.bytes = 2_500
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `another quality starts with an empty folder`() = queueTest { rig ->
        val id = rig.job(rig.clip(1), quality = VideoQuality.P480)
        val folder = rig.workDirs.dirFor(id)
        File(folder, "quality").writeText("BEST")
        File(folder, "media.137.mp4.part").writeText("half")
        rig.engine.onDownload = { request, _ ->
            assertThat(request.workDir.list()).asList().containsExactly("quality")
            rig.fetched(request)
        }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `a new file replaces the old one, protection stays`() = queueTest { rig ->
        val clip = rig.clip(1)
        rig.job(clip)
        rig.runner.runEligible()
        val old = rig.db.media().ofKind(clip, MediaKind.VIDEO)!!
        rig.media.setProtected(old.id, true)
        rig.job(clip, quality = VideoQuality.P480)
        rig.runner.runEligible()

        val now = rig.db.media().allOfClip(clip).single()
        assertThat(now.uri).isNotEqualTo(old.uri)
        assertThat(now.isProtected).isTrue()
        assertThat(rig.store.files.keys).containsExactly(now.uri)
        assertThat(rig.db.trash().all()).isEmpty()
    }

    @Test
    fun `TC-FILE-4 a file that can't be made is never done`() = queueTest { rig ->
        for ((n, code) in listOf(ErrorCode.FORMAT_UNAVAILABLE, ErrorCode.MERGE_FAILED).withIndex()) {
            val clip = rig.clip(n + 1)
            val id = rig.job(clip)
            if (n == 0) rig.engine.onDownload = { _, _ -> failed(code) } else rig.engine.onDownload = { request, _ -> rig.fetched(request) }
            rig.joiner.onJoin = { failed(ErrorCode.MERGE_FAILED) }
            rig.runner.runEligible()
            assertThat(rig.row(id)!!.let { it.state to it.errorCode }).isEqualTo(JobState.FAILED to code)
            assertThat(rig.db.media().allOfClip(clip)).isEmpty()
            rig.assertNothingLeft(id)
        }
    }

    @Test
    fun `a smaller picture than asked for is told`() = queueTest { rig ->
        rig.job(rig.clip(1), quality = VideoQuality.BEST)
        rig.runner.runEligible()
        assertThat(rig.ended.single().lower).isEqualTo(LowerQuality(VideoQuality.BEST, VideoQuality.P720))
    }

    // ---- Addresses ----

    @Test
    fun `TC-SEC-8 an unresolved link never reaches the engine`() = queueTest { rig ->
        val id = rig.job(rig.clip(1, Platform.FACEBOOK, share = true), quality = null)
        rig.runner.runEligible()
        // The resolver can't reach anything here, so it says OFFLINE until the tries are used up.
        assertThat(rig.row(id)!!.let { it.state to it.errorCode }).isEqualTo(JobState.FAILED to ErrorCode.OFFLINE)
        assertThat(rig.engine.urls).isEmpty()
    }

    // ---- Killed ----

    @Test
    fun `TC-JOB-19 killed at any step, one file and one row or none`() = queueTest { rig ->
        val steps = listOf("before create", "after create", "before write", "after write", "before finish", "after finish", "before delete")
        for ((n, step) in steps.withIndex()) {
            val clip = rig.clip(n + 1)
            rig.job(clip)
            rig.runner.runEligible()
            val old = rig.db.media().ofKind(clip, MediaKind.VIDEO)!!.uri
            val id = rig.job(clip, quality = VideoQuality.P480)
            // A process that hangs at this step for ever is as good as killed there.
            rig.gallery.killAt = step
            val process = rig.processScope.launch { rig.runner.runEligible() }
            rig.until("killed $step") { rig.gallery.hits >= 1 }
            rig.gallery.killAt = null
            rig.gallery.hits = 0

            // The next start of the app.
            rig.runner = rig.newRunner()
            rig.recovery().run()
            val rows = rig.db.media().allOfClip(clip)
            assertWithMessage(step).that(rows).hasSize(1)
            assertWithMessage(step).that(rig.store.files.keys.filter { "Clip ${n + 1} " in it }).containsExactly(rows.single().uri)
            assertWithMessage(step).that(rig.store.pending).isEmpty()
            if (step == "before delete") {
                assertThat(rows.single().uri).isNotEqualTo(old)
                assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
            } else {
                assertThat(rows.single().uri).isEqualTo(old)
                assertThat(rig.row(id)!!.let { it.state to it.interruptions }).isEqualTo(JobState.QUEUED to 1)
                rig.runner.runEligible()
                assertWithMessage(step).that(rig.row(id)!!.state).isEqualTo(JobState.DONE)
            }
            assertWithMessage(step).that(rig.store.files.keys.filter { "Clip ${n + 1} " in it }).hasSize(1)
            assertWithMessage(step).that(rig.folder(id).exists()).isFalse()
            assertWithMessage("$step: the old process did nothing more").that(process.isActive).isTrue()
        }
    }

    @Test
    fun `TC-JOB-8 killed while it runs, it goes on in the same folder`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.db.jobs().start(id, rig.clock.now())
        val folder = rig.workDirs.dirFor(id)
        File(folder, "quality").writeText("P720")
        File(folder, "media.136.mp4.part").writeText("half")

        rig.recovery().run()
        rig.engine.onDownload = { request, _ ->
            assertThat(File(request.workDir, "media.136.mp4.part").readText()).isEqualTo("half")
            rig.fetched(request)
        }
        rig.runner.runEligible()

        assertThat(rig.row(id)!!.let { it.state to it.interruptions }).isEqualTo(JobState.DONE to 1)
    }

    @Test
    fun `TC-JOB-17 a job that kills the app five times is given up`() = queueTest { rig ->
        val a = rig.job(rig.clip(1))
        val b = rig.job(rig.clip(2))
        repeat(5) {
            assertThat(rig.db.jobs().start(a, rig.clock.now())).isEqualTo(1)
            rig.recovery().run()
        }
        rig.runner.runEligible()
        assertThat(rig.row(a)!!.let { it.state to it.errorCode }).isEqualTo(JobState.FAILED to ErrorCode.UNKNOWN)
        assertThat(rig.row(b)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `TC-JOB-11 mobile data for one of two`() = queueTest { rig ->
        rig.network.state.value = NetworkState.METERED
        val ids = (1..2).map { rig.job(rig.clip(it)) }
        rig.runner.runEligible()
        assertThat(rig.engine.downloads).isEmpty()

        rig.jobs.useMobileData(ids[1])
        rig.runner.runEligible()
        assertThat(ids.map { rig.row(it)!!.state }).containsExactly(JobState.QUEUED, JobState.DONE).inOrder()
    }
}
