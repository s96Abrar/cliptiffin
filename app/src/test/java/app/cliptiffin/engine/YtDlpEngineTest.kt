package app.cliptiffin.engine

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.fakes.FakeEngineProgram
import app.cliptiffin.fakes.FakeEngineUpdater
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val YOUTUBE = "https://www.youtube.com/watch?v=AAAAAAAAAAA"
private const val FACEBOOK = "https://www.facebook.com/reel/100000000000001"

class YtDlpEngineTest {

    @get:Rule val folder = TemporaryFolder()

    private lateinit var program: FakeEngineProgram
    private lateinit var work: File
    private val updater = FakeEngineUpdater()

    @Before
    fun setUp() {
        program = FakeEngineProgram(folder.newFolder("engine")).apply { prepare() }
        work = File(folder.root, "work/7")
    }

    private fun engine(io: CoroutineDispatcher = Dispatchers.Unconfined) =
        YtDlpEngine(program, updater, EngineGate(), AppDispatchers(Dispatchers.Unconfined, io, Dispatchers.Unconfined))

    private fun request(platform: Platform = Platform.YOUTUBE, kind: DownloadKind = DownloadKind.VIDEO) = DownloadRequest(
        7, if (platform == Platform.YOUTUBE) YOUTUBE else FACEBOOK, platform, kind, VideoQuality.P720, work,
    )

    /** Plays a download: writes the files and says so. */
    private fun downloads(vararg names: String) {
        program.answer = { _, line ->
            for (name in names) {
                val file = File(work, name).apply { writeText("content") }
                line("[download] Destination: ${file.path}")
                line("[download] 100% of    2.86MiB in 00:00:00 at 318.78MiB/s")
            }
            ""
        }
    }

    private fun Outcome<*>.code() = (this as Outcome.Err).error.code

    // ---- What may be asked ----

    @Test
    fun `TC-SEC-8 only an address LinkParser made reaches the engine`() = runTest {
        val refused = listOf(
            "https://www.facebook.com/share/r/1AbCdEfGhI/", "https://www.facebook.com/share/1AbCdEfGhI/", "https://fb.watch/abcDEF123/",
            "https://youtu.be/AAAAAAAAAAA", "https://www.youtube.com/shorts/AAAAAAAAAAA", "$YOUTUBE&list=1", " $YOUTUBE", "$YOUTUBE ",
            "$YOUTUBE\n--exec", "https://example.invalid/", "--exec", "", "https://www.youtube.com.example.invalid/watch?v=AAAAAAAAAAA",
            "HTTPS://www.youtube.com/watch?v=AAAAAAAAAAA", "https://m.facebook.com/reel/100000000000001", "file:///etc/hosts",
        )
        for (url in refused) {
            assertWithMessage(url).that(engine().details(url)).isEqualTo(Outcome.Err(AppError(ErrorCode.UNKNOWN)))
            assertWithMessage(url).that(engine().captions(url, listOf("en"), work).code()).isEqualTo(ErrorCode.UNKNOWN)
            assertWithMessage(url).that(engine().download(request().copy(url = url)) {}.code()).isEqualTo(ErrorCode.UNKNOWN)
        }
        assertThat(program.calls).isEmpty()
        assertThat(updater.calls).isEmpty()
    }

    @Test
    fun `TC-SEC-8 a Facebook address in a YouTube request is refused`() = runTest {
        assertThat(engine().download(request().copy(url = FACEBOOK)) {}.code()).isEqualTo(ErrorCode.UNKNOWN)
        assertThat(program.calls).isEmpty()
    }

    @Test
    fun `TC-SEC-7 nothing runs when the engine isn't ready`() = runTest {
        updater.ready = Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY))
        assertThat(engine().details(YOUTUBE).code()).isEqualTo(ErrorCode.ENGINE_NOT_READY)
        assertThat(engine().download(request()) {}.code()).isEqualTo(ErrorCode.ENGINE_NOT_READY)
        assertThat(engine().version().code()).isEqualTo(ErrorCode.ENGINE_NOT_READY)
        assertThat(program.calls).isEmpty()
    }

    // ---- Answers ----

    @Test
    fun `details`() = runTest {
        program.answer = { _, _ -> checkNotNull(javaClass.getResource("/fixtures/formats-landscape.info.json")).readText() }
        val details = (engine().details(YOUTUBE) as Outcome.Ok).value
        assertThat(details.id).isEqualTo("AAAAAAAAAAA")
        assertThat(details.sizes).hasSize(4)
        assertThat(program.calls.single().url).isEqualTo(YOUTUBE)
        assertThat(program.calls.single().options).isEqualTo(YtDlpCommands.details())
        assertThat(updater.calls).containsExactly("ensureReady")
    }

    @Test
    fun `a video from YouTube is two files, with progress`() = runTest {
        downloads("media.136.mp4", "media.140.m4a")
        val progress = mutableListOf<EngineProgress>()
        val media = (engine().download(request(), progress::add) as Outcome.Ok).value
        assertThat(media).isEqualTo(DownloadedMedia(File(work, "media.136.mp4"), File(work, "media.140.m4a")))
        assertThat(progress).containsExactly(
            EngineProgress(null, JobStage.FETCHING), EngineProgress(90, JobStage.DOWNLOADING), EngineProgress(100, JobStage.DOWNLOADING),
        ).inOrder()
        assertThat(program.calls).hasSize(1)
    }

    @Test
    fun `a video from Facebook is one file, sound is one file`() = runTest {
        downloads("media.hd.mp4")
        assertThat(engine().download(request(Platform.FACEBOOK)) {}).isEqualTo(Outcome.Ok(DownloadedMedia(File(work, "media.hd.mp4"), null)))
        downloads("audio.sd.mp4")
        assertThat(engine().download(request(Platform.FACEBOOK, DownloadKind.AUDIO)) {})
            .isEqualTo(Outcome.Ok(DownloadedMedia(null, File(work, "audio.sd.mp4"))))
        downloads("speech.140.m4a")
        assertThat(engine().download(request(kind = DownloadKind.SPEECH)) {})
            .isEqualTo(Outcome.Ok(DownloadedMedia(null, File(work, "speech.140.m4a"))))
    }

    @Test
    fun `TC-CMD-4 only sound arrives for a video`() = runTest {
        downloads("media.140.m4a")
        assertThat(engine().download(request()) {}.code()).isEqualTo(ErrorCode.FORMAT_UNAVAILABLE)
        downloads()
        assertThat(engine().download(request()) {}.code()).isEqualTo(ErrorCode.FORMAT_UNAVAILABLE)
        assertThat(engine().download(request(kind = DownloadKind.AUDIO)) {}.code()).isEqualTo(ErrorCode.FORMAT_UNAVAILABLE)
    }

    @Test
    fun `TC-CMD-4 a video without sound is right only when the site has none`() = runTest {
        for ((sound, expected) in listOf("opus" to null, "none" to File(work, "media.136.mp4"))) {
            downloads("media.136.mp4")
            val play = program.answer
            program.answer = { call, line ->
                if ("--dump-single-json" in call.options) """{"id":"a","formats":[{"format_id":"251","acodec":"$sound"}]}""" else play(call, line)
            }
            val answer = engine().download(request()) {}
            if (expected == null) assertThat(answer.code()).isEqualTo(ErrorCode.FORMAT_UNAVAILABLE)
            else assertThat(answer).isEqualTo(Outcome.Ok(DownloadedMedia(expected, null)))
        }
    }

    @Test
    fun `an older file in the folder is not taken for the new one`() = runTest {
        work.mkdirs()
        File(work, "media.137.mp4").writeText("from an earlier try")
        downloads("media.136.mp4", "media.140.m4a")
        assertThat((engine().download(request()) {} as Outcome.Ok).value.video?.name).isEqualTo("media.136.mp4")
    }

    @Test
    fun `a live video is not downloaded`() = runTest {
        program.answer = { _, line -> line("[download] A title does not pass filter (!is_live), skipping .."); "" }
        assertThat(engine().download(request()) {}.code()).isEqualTo(ErrorCode.LIVE_NOT_SUPPORTED)
    }

    // ---- Captions ----

    private fun captionsPerPass(vararg files: List<String>) {
        var pass = 0
        program.answer = { _, _ -> files.getOrElse(pass++) { emptyList() }.forEach { File(work, it).writeText("{}") }; "" }
    }

    @Test
    fun `captions stop at the first pass that finds any`() = runTest {
        captionsPerPass(listOf("subs.en.json3", "subs.bn.json3"))
        assertThat(engine().captions(YOUTUBE, listOf("bn", "en"), work))
            .isEqualTo(Outcome.Ok(CaptionFile(File(work, "subs.bn.json3"), "bn", automatic = false)))
        assertThat(program.calls).hasSize(1)

        captionsPerPass(emptyList(), listOf("subs.fr-orig.json3"))
        assertThat(engine().captions(YOUTUBE, listOf("bn", "en"), work))
            .isEqualTo(Outcome.Ok(CaptionFile(File(work, "subs.fr-orig.json3"), "fr", automatic = true)))

        captionsPerPass(emptyList(), emptyList(), listOf("subs.sw.vtt", "subs.de.vtt", "subs.de.vtt.part"))
        assertThat(engine().captions(YOUTUBE, listOf("bn", "en"), work))
            .isEqualTo(Outcome.Ok(CaptionFile(File(work, "subs.de.vtt"), "de", automatic = false)))

        captionsPerPass()
        assertThat(engine().captions(YOUTUBE, listOf("bn", "en"), work)).isEqualTo(Outcome.Ok(null))
    }

    /** Seen on the live site: `en-orig` arrived, then `en` was refused and the engine ended with an error. */
    @Test
    fun `captions that arrived before an error are used`() = runTest {
        program.answer = { _, _ ->
            File(work, "subs.en-orig.json3").writeText("{}")
            throw EngineFailure("ERROR: Unable to download video subtitles for 'en': HTTP Error 429: Too Many Requests")
        }
        assertThat(engine().captions(YOUTUBE, listOf("en"), work))
            .isEqualTo(Outcome.Ok(CaptionFile(File(work, "subs.en-orig.json3"), "en", automatic = false)))
        program.answer = { _, _ -> throw EngineFailure("ERROR: HTTP Error 429: Too Many Requests") }
        assertThat(engine().captions(YOUTUBE, listOf("en"), work).code()).isEqualTo(ErrorCode.RATE_LIMITED)
    }

    // ---- Failures and cancelling ----

    @Test
    fun `TC-SEC-10 an error has a code and clean words`() = runTest {
        program.answer = { _, _ -> throw EngineFailure("x".repeat(30_000) + "\nERROR: [youtube] AAAAAAAAAAA: Private video. See $YOUTUBE") }
        val error = (engine().details(YOUTUBE) as Outcome.Err).error
        assertThat(error.code).isEqualTo(ErrorCode.PRIVATE_OR_REMOVED)
        assertThat(error.detail).endsWith("ERROR: [youtube] <…>: Private video. See <…>")
        assertThat(error.detail!!.length).isAtMost(2_000)
    }

    @Test
    fun `TC-SEC-10 a link that is cut in two leaves nothing behind`() = runTest {
        for (extra in 1_900..2_010) {
            program.answer = { _, _ -> throw EngineFailure("ERROR: $YOUTUBE " + "x".repeat(extra)) }
            assertThat((engine().details(YOUTUBE) as Outcome.Err).error.detail).doesNotContain("AAAA")
        }
    }

    @Test
    fun `no exception leaves the engine, and none carries the output in its message`() = runTest {
        assertThat(EngineFailure("secret").message).isNull()
        assertThat(EngineFailure("secret").toString()).doesNotContain("secret")
        for (e in listOf(IllegalStateException("a title"), NullPointerException(), java.io.IOException("a link"))) {
            program.answer = { _, _ -> throw e }
            assertThat(engine().details(YOUTUBE)).isEqualTo(Outcome.Err(AppError(ErrorCode.UNKNOWN)))
        }
        program.answer = { _, _ -> "<html>" }
        assertThat(engine().details(YOUTUBE)).isEqualTo(Outcome.Err(AppError(ErrorCode.UNKNOWN)))
        program.answer = { _, _ -> throw EngineFailure("Cannot run program: error=2", started = false) }
        assertThat(engine().details(YOUTUBE).code()).isEqualTo(ErrorCode.ENGINE_NOT_READY)
    }

    @Test
    fun `TC-JOB-18 cancelling interrupts the engine and is no error`() = runTest {
        for (asFailure in listOf(false, true)) {
            Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
                val running = CompletableDeferred<Unit>()
                val interrupted = CountDownLatch(1)
                program.answer = { _, _ ->
                    running.complete(Unit)
                    try {
                        CountDownLatch(1).await()
                    } catch (e: InterruptedException) {
                        interrupted.countDown()
                        // The library may answer with its own exception when it is stopped.
                        throw if (asFailure) EngineFailure("") else e
                    }
                    ""
                }
                val result = async { engine(io).download(request()) {} }
                running.await()
                result.cancelAndJoin()
                assertThat(interrupted.count).isEqualTo(0)
                assertThat(result.isCancelled).isTrue()
            }
        }
    }

    @Test
    fun `TC-META-6 details never run side by side`() = runTest {
        Executors.newFixedThreadPool(8).asCoroutineDispatcher().use { io ->
            val engine = engine(io)
            var now = 0
            var most = 0
            program.answer = { _, _ ->
                synchronized(this@YtDlpEngineTest) { now++; most = maxOf(most, now) }
                CountDownLatch(1).await(5, java.util.concurrent.TimeUnit.MILLISECONDS)
                synchronized(this@YtDlpEngineTest) { now-- }
                """{"id":"a"}"""
            }
            val calls = List(15) { launch { engine.details(YOUTUBE) } }
            calls.forEach { it.join() }
            assertThat(most).isEqualTo(1)
            assertThat(program.calls).hasSize(15)
        }
    }
}
