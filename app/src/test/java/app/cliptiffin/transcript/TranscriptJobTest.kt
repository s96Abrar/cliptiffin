package app.cliptiffin.transcript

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
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.engine.CaptionFile
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.fakes.FakeVideoEngine.Companion.failed
import app.cliptiffin.files.JoinedMedia
import app.cliptiffin.files.WorkDirs
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.fixture
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith

/** The real queue, with a fake engine and a fake service. */
@RunWith(AndroidJUnit4::class)
class TranscriptJobTest {
    private suspend fun QueueRig.text(clip: Long) = job(clip, JobType.TRANSCRIPT, null)
    private suspend fun QueueRig.stored(clip: Long) = transcripts.transcript(clip).first()
    private suspend fun QueueRig.agreed() {
        keys.write("gsk_not_a_real_key")
        settings.update { it.copy(consentedService = ServiceId.GROQ) }
    }
    private fun QueueRig.captions(name: String, language: String = "en", automatic: Boolean = false, content: String = fixture(name)) {
        engine.onCaptions = { _, _, folder ->
            Outcome.Ok(CaptionFile(File(folder, "subs.$language.${name.substringAfterLast('.')}").apply { writeText(content) }, language, automatic))
        }
    }
    private fun QueueRig.sound() {
        engine.onDownload = { request, _ -> Outcome.Ok(DownloadedMedia(null, File(request.workDir, "speech.140.m4a").apply { writeText("sound") })) }
        joiner.onJoin = { Outcome.Ok(JoinedMedia(60_000, null, true)) }
    }
    private suspend fun QueueRig.assertFailed(id: Long, code: ErrorCode) {
        assertThat(row(id)!!.state to row(id)!!.errorCode).isEqualTo(JobState.FAILED to code)
        assertThat(folder(id).exists()).isFalse()
    }

    @Test
    fun `TC-CAP-3 captions are stored with their source and found by search, nobody else is asked`() = queueTest { rig ->
        rig.captions("captions-manual.srt", "bn")
        val clip = rig.clip(1)
        val id = rig.text(clip)
        rig.runner.runEligible()

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        val view = rig.stored(clip)!!
        assertThat(Triple(view.language, view.source, view.segments)).isEqualTo(Triple("bn", TranscriptSource.CAPTIONS, expectedLines("captions-manual.expected.json")))
        assertThat(SearchRepository(rig.db).search("চাল").single().segmentIndex).isEqualTo(0)
        assertThat(rig.folder(id).exists()).isFalse()
        assertThat(rig.service.sent).isEmpty()
        assertThat(rig.ended.single().let { it.type to it.error }).isEqualTo(JobType.TRANSCRIPT to null)

        rig.captions("captions-rolling.vtt", "en", automatic = true)
        val other = rig.clip(2)
        rig.text(other)
        rig.runner.runEligible()
        assertThat(rig.stored(other)!!.let { it.source to it.segments }).isEqualTo(TranscriptSource.AUTO_CAPTIONS to expectedLines("captions-rolling.expected.json"))
    }

    @Test
    fun `the languages of the phone, or the chosen one alone`() = queueTest { rig ->
        val asked = mutableListOf<List<String>>()
        rig.engine.onCaptions = { _, languages, _ -> asked += languages; Outcome.Ok(null) }
        rig.phoneLanguages = listOf("bn", "en", "bn", "", "ar")
        rig.text(rig.clip(1))
        rig.runner.runEligible()
        rig.settings.update { it.copy(transcriptLanguage = "ur") }
        rig.text(rig.clip(2))
        rig.runner.runEligible()
        assertThat(asked).containsExactly(listOf("bn", "en"), listOf("ur")).inOrder()
    }

    @Test
    fun `TC-TRN-1 without captions the sound goes to the service, and is gone afterwards`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        rig.settings.update { it.copy(transcriptLanguage = "bn") }
        val clip = rig.clip(1, Platform.FACEBOOK)
        val id = rig.text(clip)
        rig.service.onTranscribe = { file ->
            assertThat(file.parentFile!!.list()!!.filter { it.startsWith("speech") }).containsExactly("speech.m4a")   // what was fetched is gone already
            rig.until("the stage in the row") { rig.row(id)!!.stage == JobStage.TRANSCRIBING }
            Outcome.Ok(ServiceTranscript("bn", listOf(Segment(0, 1, "শোনা"))))
        }
        rig.runner.runEligible()

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.service.sent).containsExactly(Triple("speech.m4a", true, "bn"))
        assertThat(rig.stored(clip)!!.let { it.source to it.segments.single().text }).isEqualTo(TranscriptSource.SERVICE to "শোনা")
        assertThat(rig.folder(id).exists()).isFalse()
    }

    @Test
    fun `the sound of a stored file is used, and fetched only when that can't be read`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        suspend fun stored(clip: Long, kind: MediaKind, isThere: Boolean = true) {
            val uri = "content://fake/$clip-$kind"
            if (isThere) rig.store.files[uri] = 5
            rig.db.media().insert(MediaFileEntity(clipId = clip, kind = kind, uri = uri, inGallery = true, mime = "", sizeBytes = 5, lastUsedAt = 0, createdAt = 0))
        }
        val both = rig.clip(1).also { stored(it, MediaKind.VIDEO); stored(it, MediaKind.AUDIO) }
        val lost = rig.clip(2).also { stored(it, MediaKind.VIDEO, isThere = false) }
        rig.text(both)
        rig.text(lost)
        rig.runner.runEligible()
        assertThat(rig.store.calls).contains("read content://fake/$both-AUDIO")
        assertThat(rig.store.calls).doesNotContain("read content://fake/$both-VIDEO")
        assertThat(rig.joiner.sounds).isEqualTo(1)
        assertThat(rig.engine.downloads.map { it.url }).containsExactly("https://www.youtube.com/watch?v=aaaaaaaaaa2")
        assertThat(rig.service.sent).hasSize(2)
    }

    @Test
    fun `TC-TRN-2 without a key or without the owner's yes nothing is fetched or sent`() = queueTest { rig ->
        rig.sound()
        for (case in 1..3) {
            rig.keys.clear()
            rig.settings.update { it.copy(consentedService = if (case == 2) ServiceId.GROQ else ServiceId.NONE) }
            if (case == 3) rig.keys.write("gsk_not_a_real_key")
            val id = rig.text(rig.clip(case))
            rig.runner.runEligible()
            rig.assertFailed(id, ErrorCode.SERVICE_KEY_NEEDED)
        }
        assertThat(rig.service.sent).isEmpty()
        assertThat(rig.service.checked).isEqualTo(0)
        assertThat(rig.engine.downloads).isEmpty()
    }

    @Test
    fun `TC-TRN-2 turned off while the sound came in, so it stays here`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        rig.joiner.onJoin = { rig.keys.clear(); Outcome.Ok(JoinedMedia(60_000, null, true)) }
        val id = rig.text(rig.clip(1))
        rig.runner.runEligible()
        rig.assertFailed(id, ErrorCode.SERVICE_KEY_NEEDED)
        assertThat(rig.service.sent).isEmpty()
    }

    @Test
    fun `TC-TRN-5 too long by what the site says, by its sound, or by its size`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        suspend fun clip(n: Int, ms: Long?) = rig.clip(n).also { if (ms != null) rig.db.openHelper.writableDatabase.execSQL("UPDATE clip SET duration_ms = $ms WHERE id = $it") }
        val said = rig.text(clip(1, 1_201_000))
        rig.runner.runEligible()
        rig.assertFailed(said, ErrorCode.TOO_LONG)
        assertThat(rig.engine.downloads).isEmpty()

        rig.joiner.onJoin = { Outcome.Ok(JoinedMedia(1_260_000, null, true)) }
        val heard = rig.text(clip(2, null))
        rig.runner.runEligible()
        rig.assertFailed(heard, ErrorCode.TOO_LONG)
        assertThat(rig.service.sent).isEmpty()

        rig.joiner.onJoin = { Outcome.Ok(JoinedMedia(1_200_030, null, true)) }
        val exact = rig.text(clip(3, 1_200_000))
        rig.runner.runEligible()
        assertThat(rig.row(exact)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `broken captions count as none, a refusal of the site doesn't`() = queueTest { rig ->
        rig.captions("captions-corrupt.vtt")
        val broken = rig.text(rig.clip(1))
        rig.runner.runEligible()
        rig.assertFailed(broken, ErrorCode.SERVICE_KEY_NEEDED)
        rig.engine.onCaptions = { _, _, _ -> failed(ErrorCode.RATE_LIMITED) }
        val refused = rig.text(rig.clip(2))
        rig.runner.runEligible()
        rig.assertFailed(refused, ErrorCode.RATE_LIMITED)
    }

    @Test
    fun `the site changed, one update and one more try`() = queueTest { rig ->
        var tries = 0
        rig.updater.onUpdate = { EngineUpdateResult.Updated("2027.01.01") }
        rig.engine.onCaptions = { _, _, _ -> tries++; failed(ErrorCode.EXTRACTOR_OUTDATED) }
        val id = rig.text(rig.clip(1))
        rig.runner.runEligible()
        assertThat(tries).isEqualTo(2)
        rig.assertFailed(id, ErrorCode.EXTRACTOR_OUTDATED)
    }

    @Test
    fun `the service's answers, and when to come back`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        val answers = listOf(
            AppError(ErrorCode.SERVICE_LIMIT, retryAtMs = 5), AppError(ErrorCode.SERVICE_KEY_REJECTED), AppError(ErrorCode.NO_SPEECH), AppError(ErrorCode.TRANSCRIBE_FAILED, detail = "HTTP 500"),
        )
        answers.forEachIndexed { index, error ->
            rig.service.onTranscribe = { Outcome.Err(error) }
            val id = rig.text(rig.clip(index + 1))
            rig.runner.runEligible()
            rig.assertFailed(id, error.code)
            assertThat(rig.row(id)!!.retryAt).isEqualTo(error.retryAtMs)
        }
        assertThat(rig.service.sent).hasSize(4)
        rig.joiner.onJoin = { failed(ErrorCode.MERGE_FAILED) }
        val damaged = rig.text(rig.clip(5))
        rig.runner.runEligible()
        rig.assertFailed(damaged, ErrorCode.TRANSCRIBE_FAILED)
        rig.space.bytes = 90_000_000
        val full = rig.text(rig.clip(6))
        rig.runner.runEligible()
        assertThat(rig.row(full)!!.let { it.errorCode to it.bytesNeeded }).isEqualTo(ErrorCode.STORAGE_FULL to 10_000_000L)
    }

    @Test
    fun `TC-JOB-20 captions run on mobile data beside a waiting video, the sound waits for Wi-Fi`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        rig.network.state.value = NetworkState.METERED
        val clip = rig.clip(1)
        val video = rig.job(clip)
        val text = rig.text(clip)
        rig.runner.runEligible()

        assertThat(rig.engine.urls).hasSize(1)                             // the captions, asked at once
        assertThat(rig.row(video)!!.state).isEqualTo(JobState.QUEUED)
        assertThat(rig.row(text)!!.let { it.state to it.needsMedia }).isEqualTo(JobState.QUEUED to true)
        assertThat(rig.jobs.observe().first().first { it.jobId == text }.waitingForWifi).isTrue()
        assertThat(rig.service.sent).isEmpty()

        // "Use mobile data" for this one only. The captions are not asked for again.
        rig.jobs.useMobileData(text)
        rig.runner.runEligible()
        assertThat(rig.row(text)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.engine.urls).hasSize(2)
        assertThat(rig.row(video)!!.state).isEqualTo(JobState.QUEUED)
    }

    @Test
    fun `Wi-Fi lost while sending stops it, and it starts afresh`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        val there = CompletableDeferred<Unit>()
        rig.service.onTranscribe = { there.complete(Unit); awaitCancellation() }
        val id = rig.text(rig.clip(1))
        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        rig.network.state.value = NetworkState.METERED
        run.join()
        assertThat(rig.row(id)!!.let { it.state to it.needsMedia }).isEqualTo(JobState.QUEUED to true)
        assertThat(rig.folder(id).list()!!.toList()).containsNoneOf("speech.m4a", "speech.140.m4a")
    }

    @Test
    fun `TC-JOB-3 and TC-TRN-6 cancel at every step leaves no sound, and the next job runs`() = queueTest { rig ->
        rig.agreed()
        listOf("captions", "fetching", "joining", "sending").forEachIndexed { index, place ->
            val there = CompletableDeferred<Unit>()
            suspend fun stopHere(name: String) {
                if (name != place) return
                there.complete(Unit)
                awaitCancellation()
            }
            rig.engine.onCaptions = { _, _, _ -> stopHere("captions"); Outcome.Ok(null) }
            rig.engine.onDownload = { request, _ ->
                val file = File(request.workDir, "speech.140.m4a").apply { writeText("half") }
                stopHere("fetching")
                Outcome.Ok(DownloadedMedia(null, file))
            }
            rig.joiner.onJoin = { stopHere("joining"); Outcome.Ok(JoinedMedia(1_000, null, true)) }
            rig.service.onTranscribe = { stopHere("sending"); error("not here") }
            val clip = rig.clip(index + 1)
            val id = rig.text(clip)
            val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
            there.await()
            rig.jobs.cancel(id)
            run.join()
            assertWithMessage(place).that(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
            assertWithMessage(place).that(rig.folder(id).exists()).isFalse()
            assertWithMessage(place).that(rig.stored(clip)).isNull()
        }
        assertThat(rig.ended).isEmpty()
        rig.captions("captions-manual.srt")
        val next = rig.text(rig.clip(9))
        rig.runner.runEligible()
        assertThat(rig.row(next)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `cancelled in the last moment stores nothing`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        val clip = rig.clip(1)
        val id = rig.text(clip)
        rig.service.onTranscribe = { rig.db.jobs().cancel(id, 1); Outcome.Ok(ServiceTranscript("en", listOf(Segment(0, 1, "late")))) }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(rig.stored(clip)).isNull()
    }

    @Test
    fun `TC-TRN-6 killed while sending, the sound is gone after the next start`() = queueTest { rig ->
        rig.agreed()
        val id = rig.text(rig.clip(1))
        rig.db.jobs().start(id, 1)
        rig.db.jobs().setNeedsMedia(id)
        File(rig.workDirs.dirFor(id), "speech.m4a").writeText("sound")
        val video = rig.job(rig.clip(2))
        rig.db.jobs().start(video, 1)
        File(rig.workDirs.dirFor(video), "media.136.mp4.part").writeText("half")
        rig.recovery().run()
        assertThat(rig.folder(id).exists()).isFalse()
        assertThat(rig.folder(video).list()!!.toList()).contains("media.136.mp4.part")
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.QUEUED)
    }

    @Test
    fun `a text the owner added meanwhile stays`() = queueTest { rig ->
        val clip = rig.clip(1)
        val id = rig.text(clip)
        rig.engine.onCaptions = { _, _, folder ->
            rig.transcripts.replace(clip, null, TranscriptSource.IMPORTED, listOf(Segment(-1, -1, "mine")))
            Outcome.Ok(CaptionFile(File(folder, "subs.en.srt").apply { writeText(fixture("captions-manual.srt")) }, "en", false))
        }
        rig.runner.runEligible()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.stored(clip)!!.segments.single().text).isEqualTo("mine")

        val again = rig.text(clip)
        rig.runner.runEligible()
        assertThat(rig.row(again)!!.state).isEqualTo(JobState.DONE)
        assertThat(rig.engine.urls).hasSize(1)
        assertThat(rig.stored(clip)!!.source).isEqualTo(TranscriptSource.IMPORTED)
    }

    @Test
    fun `TC-TRN-6 killed after the sound was sent, it is not sent again`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        val id = rig.text(rig.clip(1))
        rig.db.jobs().start(id, 1)
        rig.db.jobs().setNeedsMedia(id)
        val folder = rig.workDirs.dirFor(id)
        File(folder, WorkDirs.QUALITY).writeText("-")                       // as the queue leaves it
        File(folder, "speech.m4a").writeText("sound")
        File(folder, TranscriptService.SENT).createNewFile()
        rig.recovery().run()
        assertThat(folder.list()!!.toList()).doesNotContain("speech.m4a")
        rig.runner.runEligible()
        assertThat(rig.service.sent).isEmpty()
        rig.assertFailed(id, ErrorCode.TRANSCRIBE_FAILED)
        // The owner asks again: that is their choice, and it goes.
        rig.jobs.retry(id)
        rig.runner.runEligible()
        assertThat(rig.service.sent).hasSize(1)
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `Wi-Fi lost while waiting for the answer, the sound is not sent again`() = queueTest { rig ->
        rig.agreed()
        rig.sound()
        val there = CompletableDeferred<Unit>()
        rig.service.onTranscribe = { sound ->
            File(sound.parentFile, TranscriptService.SENT).createNewFile()      // as the real service does
            there.complete(Unit)
            awaitCancellation()
        }
        val id = rig.text(rig.clip(1))
        val run = launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()
        rig.network.state.value = NetworkState.METERED
        run.join()
        rig.network.state.value = NetworkState.UNMETERED
        rig.runner.runEligible()
        assertThat(rig.service.sent).hasSize(1)
        rig.assertFailed(id, ErrorCode.TRANSCRIBE_FAILED)
    }
}
