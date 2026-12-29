package app.cliptiffin.engine

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeEngineProgram
import app.cliptiffin.fakes.FakeGitHub
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val OLD = "2026.11.1"
private const val NEW = "2026.12.20"
private const val BUNDLED = "2025.11.12"

class EngineUpdaterTest {

    @get:Rule val temporary = TemporaryFolder()

    /** The app is killed: nothing after this line happens, not even what a `finally` would do to the files. */
    private class Killed : Error()

    /** Kills the app before change number [at]. */
    private class Killer(private val at: Int) : () -> Unit {
        var count = 0
        override fun invoke() {
            if (++count > at) throw Killed()
        }
    }

    private val clock = FakeClock()
    private val site = FakeGitHub(clock)
    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private lateinit var folder: File
    private lateinit var settings: SettingsRepository
    private lateinit var program: FakeEngineProgram
    private val gate = EngineGate()
    private var certificatesAreRight = true
    private var newEngines = 0
    private val background = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @Before
    fun start() {
        site.start()
        folder = File(temporary.root, "engine")
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(temporary.root, "s.preferences_pb") })
        program = FakeEngineProgram(folder)
    }

    @After
    fun stop() {
        site.close()
        scope.cancel()
        background.close()
    }

    private fun updater(killer: () -> Unit = {}): YtDlpUpdater {
        program = FakeEngineProgram(folder, beforeStep = killer).apply { answer = this@EngineUpdaterTest.program.answer }
        return YtDlpUpdater(
            program, certificates { certificatesAreRight }, EngineReleases(site.client, clock, site::isSigned), gate, settings,
            AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined), clock, killer, { killer(); newEngines++ },
        )
    }

    private fun certificates(areRight: () -> Boolean) = object : CaBundle {
        override fun install() = areRight()
    }

    private fun file(name: String) = File(folder, name)
    private fun inUse() = file("yt-dlp").readText().removePrefix("engine ")

    private fun install(version: String) {
        folder.mkdirs()
        file("yt-dlp").writeText("engine $version")
    }

    private suspend fun checkedAt(at: Long) = settings.update { it.copy(engineCheckedAt = at) }

    private fun assertTidy() {
        assertThat(file("yt-dlp.new").exists()).isFalse()
        assertThat(file("yt-dlp.unverified").exists()).isFalse()
    }

    private val ok = Outcome.Ok(Unit)
    private fun EngineUpdateResult.error() = (this as EngineUpdateResult.Failed).error.code

    // ---- When it checks ----

    @Test
    fun `TC-ENG-1 the first use updates, and takes a release of today`() = runTest {
        site.release(NEW, ageMs = HOUR)
        val updater = updater()
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(inUse()).isEqualTo(NEW)
        assertThat(updater.status.value).isEqualTo(EngineStatus(NEW, clock.time, lastCheckOk = true, updating = false))
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(clock.time)
        assertTidy()
    }

    @Test
    fun `TC-ENG-1 again after a day, not before, and only releases of 3 days`() = runTest {
        install(OLD)
        checkedAt(clock.time)
        site.release(NEW, ageMs = 2 * DAY)
        val updater = updater()
        clock.time += 23 * HOUR
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(site.asked).isEmpty()
        clock.time += HOUR - 1
        updater.ensureReady()
        assertThat(site.asked).isEmpty()
        clock.time += 1                                                  // now the release is 3 days old
        updater.ensureReady()
        assertThat(inUse()).isEqualTo(NEW)
        assertThat(site.asked.count { "api.github.com" in it }).isEqualTo(1)
    }

    @Test
    fun `TC-ENG-1 a release of 2 days waits`() = runTest {
        install(OLD)
        checkedAt(clock.time - DAY)
        site.release(NEW, ageMs = 2 * DAY)
        val updater = updater()
        updater.ensureReady()
        assertThat(inUse()).isEqualTo(OLD)
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(clock.time)
        // The site broke: now it is taken at once.
        assertThat(updater.update(force = true)).isEqualTo(EngineUpdateResult.Updated(NEW))
        assertThat(inUse()).isEqualTo(NEW)
    }

    @Test
    fun `TC-ENG-1 never by itself when switched off, but when asked`() = runTest {
        settings.update { it.copy(engineAutoUpdate = false) }
        site.release(NEW, ageMs = 9 * DAY)
        val updater = updater()
        assertThat(updater.ensureReady()).isEqualTo(ok)
        clock.time += 9 * DAY
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(inUse()).isEqualTo(BUNDLED)
        assertThat(site.asked).isEmpty()
        assertThat(updater.update(force = true)).isEqualTo(EngineUpdateResult.Updated(NEW))
    }

    @Test
    fun `a clock that was set back doesn't stop the checks`() = runTest {
        install(OLD)
        checkedAt(clock.time + 300 * DAY)
        site.release(NEW, ageMs = 9 * DAY)
        updater().ensureReady()
        assertThat(inUse()).isEqualTo(NEW)
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(clock.time)
    }

    @Test
    fun `ten downloads that fail together ask once`() = runTest {
        install(NEW)
        checkedAt(clock.time)
        site.release(NEW)
        val updater = updater()
        assertThat(List(10) { async { updater.update(force = true) } }.awaitAll().toSet()).containsExactly(EngineUpdateResult.UpToDate)
        assertThat(site.asked).hasSize(1)
        clock.time += 5 * 60_000
        updater.update(force = true)
        assertThat(site.asked).hasSize(2)
    }

    @Test
    fun `the daily answer is not used for a site that broke`() = runTest {
        install(OLD)
        checkedAt(clock.time - DAY)
        site.release(NEW, ageMs = DAY)
        val updater = updater()
        updater.ensureReady()
        assertThat(inUse()).isEqualTo(OLD)
        assertThat(updater.update(force = true)).isEqualTo(EngineUpdateResult.Updated(NEW))
    }

    // ---- When it fails ----

    @Test
    fun `TC-ENG-2 no connection - the engine works on, and the next check is an hour later`() = runTest {
        install(OLD)
        checkedAt(clock.time - DAY)
        site.release(NEW, ageMs = 9 * DAY)
        site.list = MockResponse.Builder().code(500).build()
        val updater = updater()
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(updater.status.value.lastCheckOk).isFalse()
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(clock.time - DAY)
        clock.time += HOUR - 1
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(site.asked).hasSize(1)
        site.list = null
        clock.time += 1
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(inUse()).isEqualTo(NEW)
        assertThat(updater.status.value.lastCheckOk).isTrue()
    }

    @Test
    fun `TC-ENG-2 the first use without a connection works with the engine of the app`() = runTest {
        site.list = MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build()
        assertThat(updater().ensureReady()).isEqualTo(ok)
        assertThat(inUse()).isEqualTo(BUNDLED)
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(0)
    }

    @Test
    fun `TC-ENG-2 what went wrong`() = runTest {
        install(OLD)
        checkedAt(clock.time)
        val updater = updater()
        site.list = MockResponse.Builder().code(503).build()
        assertThat(updater.update(force = true).error()).isEqualTo(ErrorCode.OFFLINE)
        site.list = MockResponse.Builder().code(429).build()
        assertThat(updater.update(force = false).error()).isEqualTo(ErrorCode.RATE_LIMITED)
        site.list = null
        site.release(NEW, ageMs = 9 * DAY).engineEffect = SocketEffect.CloseSocket()
        assertThat(updater.update(force = false).error()).isEqualTo(ErrorCode.OFFLINE)
        assertThat(inUse()).isEqualTo(OLD)
        assertTidy()
    }

    @Test
    fun `TC-ENG-8 a refused release leaves the old engine, runs nothing, and is not asked for again that day`() = runTest {
        val bent = listOf<FakeGitHub.Files.() -> Unit>(
            { signature = signature!! + 0 }, { signature = null }, { sums = sums + 1 }, { engine += 1 }, { engine = "engine 9999".toByteArray() },
        )
        for (change in bent) {
            install(OLD)
            checkedAt(clock.time)
            val updater = updater()
            updater.ensureReady()
            site.release(NEW, ageMs = 9 * DAY).change()
            assertThat(updater.update(force = true).error()).isEqualTo(ErrorCode.UNKNOWN)
            assertThat(inUse()).isEqualTo(OLD)
            assertThat(program.calls.map { it.engine }.toSet()).containsExactly(OLD)
            assertTidy()
            val asked = site.asked.size
            clock.time += 23 * HOUR
            assertThat(updater.ensureReady()).isEqualTo(ok)
            assertThat(site.asked).hasSize(asked)
        }
        assertThat(newEngines).isEqualTo(0)
    }

    @Test
    fun `TC-ENG-8 never an older version, also not a genuine one under a new name`() = runTest {
        install(NEW)
        checkedAt(clock.time)
        val updater = updater()
        site.release(OLD, ageMs = 9 * DAY)
        assertThat(updater.update(force = true)).isEqualTo(EngineUpdateResult.UpToDate)
        assertThat(site.asked).hasSize(1)
        clock.time += HOUR
        site.release("2026.12.31", ageMs = 0, prints = OLD)              // an old signed file, listed as the newest
        assertThat(updater.update(force = true).error()).isEqualTo(ErrorCode.UNKNOWN)
        assertThat(inUse()).isEqualTo(NEW)
        assertTidy()
    }

    @Test
    fun `TC-ENG-7 an engine that doesn't start is taken back`() = runTest {
        install(OLD)
        checkedAt(clock.time)
        val updater = updater()
        val broken = site.release(NEW)
        broken.engine = "something that is no engine".toByteArray()
        broken.sums = site.signedSums("yt-dlp" to "something that is no engine").also { broken.signature = site.sign(it) }
        assertThat(updater.update(force = true).error()).isEqualTo(ErrorCode.UNKNOWN)
        assertThat(inUse()).isEqualTo(OLD)
        assertThat(updater.status.value.version).isEqualTo(OLD)
        assertThat(file("yt-dlp.prev").exists()).isFalse()
        assertTidy()
        assertThat(newEngines).isEqualTo(0)
    }

    @Test
    fun `TC-SEC-7 not ready without the right certificates, and no engine call`() = runTest {
        site.release(NEW)
        certificatesAreRight = false
        val updater = updater()
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY)))
        assertThat(updater.update(force = true).error()).isEqualTo(ErrorCode.ENGINE_NOT_READY)
        assertThat(program.calls).isEmpty()
        certificatesAreRight = true
        assertThat(updater.ensureReady()).isEqualTo(ok)
        certificatesAreRight = false                                     // changed later: found before the next call
        val calls = program.calls.size
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY)))
        assertThat(program.calls).hasSize(calls)
    }

    @Test
    fun `Python can't be unpacked`() = runTest {
        val updater = updater()
        program.prepareFails = EngineFailure("write failed: ENOSPC (No space left on device)", started = false)
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Err(AppError(ErrorCode.STORAGE_FULL)))
        program.prepareFails = EngineFailure("failed to initialize", started = false)
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY)))
        program.prepareFails = null
        assertThat(updater.ensureReady()).isEqualTo(ok)
    }

    @Test
    fun `nothing starts - Python is unpacked again next time`() = runTest {
        folder.mkdirs()
        file("yt-dlp").writeText("half")
        file("yt-dlp.unverified").createNewFile()
        program = FakeEngineProgram(folder, bundled = null)
        val updater = YtDlpUpdater(
            program, certificates { true }, EngineReleases(site.client, clock, site::isSigned), gate, settings,
            AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined), clock, onNewEngine = {},
        )
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY)))
        assertThat(program.forgotten).isEqualTo(1)
    }

    // ---- Side by side ----

    @Test
    fun `TC-ENG-4 the swap waits for a running download, the fetching doesn't`() = runTest {
        install(OLD)
        checkedAt(clock.time)
        site.release(NEW)
        val updater = updater()
        updater.ensureReady()
        val download = CompletableDeferred<Unit>()
        launch(Dispatchers.Unconfined) { gate.download { download.await() } }
        val update = async(background) { updater.update(force = true) }
        while (site.asked.none { it.endsWith("githubusercontent.com/$NEW/yt-dlp") }) yield()
        assertThat(inUse()).isEqualTo(OLD)
        assertThat(update.isCompleted).isFalse()
        download.complete(Unit)
        assertThat(update.await()).isEqualTo(EngineUpdateResult.Updated(NEW))
        assertThat(inUse()).isEqualTo(NEW)
    }

    @Test
    fun `TC-ENG-4 a daily check that is due doesn't wait for a running download`() = runTest {
        install(OLD)
        checkedAt(clock.time - DAY)
        site.release(NEW, ageMs = 9 * DAY)
        val updater = updater()
        updater.status.value.let { assertThat(it.version).isNull() }
        checkedAt(clock.time)
        updater.ensureReady()
        clock.time += DAY
        val download = CompletableDeferred<Unit>()
        launch(Dispatchers.Unconfined) { gate.download { download.await() } }
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(site.asked).isEmpty()
        download.complete(Unit)
        assertThat(updater.ensureReady()).isEqualTo(ok)
        assertThat(inUse()).isEqualTo(NEW)
    }

    @Test
    fun `cancelling an update leaves no half file and no result`() = runTest {
        install(OLD)
        checkedAt(clock.time)
        val updater = updater()
        updater.ensureReady()
        site.release(NEW)
        val asked = CompletableDeferred<Unit>()
        val goOn = CountDownLatch(1)
        site.beforeAnswer = { asked.complete(Unit); goOn.await() }
        val update = launch(background) { updater.update(force = true) }
        asked.await()
        update.cancelAndJoin()
        goOn.countDown()
        site.beforeAnswer = {}
        assertThat(inUse()).isEqualTo(OLD)
        assertThat(updater.status.value.updating).isFalse()
        assertThat(settings.settings.first().engineCheckedAt).isEqualTo(clock.time)
        assertTidy()
        assertThat(updater.update(force = true)).isEqualTo(EngineUpdateResult.Updated(NEW))
    }

    // ---- TC-ENG-6: killed anywhere ----

    /** Kills [run] before each of its changes, then a second time during the repair, and looks at what a fresh start makes of it. */
    private suspend fun killEverywhere(versions: Set<String>, prepare: suspend () -> Unit, run: suspend (YtDlpUpdater) -> Unit): Int {
        var first = 0
        while (true) {
            var second = 0
            while (true) {
                folder.deleteRecursively()
                newEngines = 0
                prepare()
                val wasKilled = isKilled(first, run)
                if (!wasKilled) return first
                checkedAt(clock.time)                                    // the repair shall not hide behind a new update
                val again = isKilled(second) { it.ensureReady() }
                val updater = updater()
                val where = "killed before change ${first + 1}, then ${second + 1}"
                assertWithMessage(where).that(updater.ensureReady()).isEqualTo(ok)
                assertWithMessage(where).that(inUse()).isIn(versions)
                if (inUse() == NEW) assertWithMessage(where).that(newEngines).isAtLeast(1)
                assertTidy()
                if (!again) break
                second++
            }
            first++
        }
    }

    private suspend fun isKilled(at: Int, run: suspend (YtDlpUpdater) -> Unit): Boolean = try {
        run(updater(Killer(at)))
        false
    } catch (_: Killed) {
        true
    }

    @Test
    fun `TC-ENG-6 killed at each step of a good update`() = runTest {
        site.release(NEW)
        val steps = killEverywhere(setOf(OLD, NEW), { install(OLD); checkedAt(clock.time) }) { it.update(force = true) }
        assertThat(steps).isAtLeast(8)
    }

    @Test
    fun `TC-ENG-6 killed at each step of an update to an engine that doesn't start`() = runTest {
        val broken = site.release(NEW)
        broken.engine = "no engine".toByteArray()
        broken.sums = site.signedSums("yt-dlp" to "no engine").also { broken.signature = site.sign(it) }
        killEverywhere(setOf(OLD), { install(OLD); checkedAt(clock.time) }) { it.update(force = true) }
    }

    @Test
    fun `TC-ENG-6 killed at each step of the very first start`() = runTest {
        site.release(NEW)
        killEverywhere(setOf(BUNDLED, NEW), { checkedAt(0) }) { it.ensureReady() }
    }

    @Test
    fun `TC-ENG-6 TC-ENG-8 killed anywhere, an old engine under a new name never stays`() = runTest {
        site.release("2026.12.31", ageMs = 0, prints = BUNDLED)     // a signed file that is older than the one in use
        killEverywhere(setOf(OLD), { install(OLD); checkedAt(clock.time) }) { it.update(force = true) }
    }

    @Test
    fun `TC-ENG-6 a half-written engine file`() = runTest {
        checkedAt(clock.time)
        for (previous in listOf(OLD, null)) {
            folder.deleteRecursively()
            folder.mkdirs()
            file("yt-dlp").writeText("eng")
            file("yt-dlp.unverified").createNewFile()
            previous?.let { file("yt-dlp.prev").writeText("engine $it") }
            assertThat(updater().ensureReady()).isEqualTo(ok)
            assertThat(inUse()).isEqualTo(previous ?: BUNDLED)
            assertTidy()
        }
    }
}
