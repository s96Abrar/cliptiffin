package app.cliptiffin.engine

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.AppError
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.fakes.FakeClock
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The real engine on a real Android, without a network: updates are switched off here. */
@RunWith(AndroidJUnit4::class)
class RealEngineTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val dispatchers = (context.applicationContext as ClipTiffinApp).container.dispatchers
    private val folder = File(context.cacheDir, "real-engine-test")
    private val scope = CoroutineScope(Job() + dispatchers.io)
    private val clock = FakeClock()
    private val program = LibraryProgram(context)
    private lateinit var settings: SettingsRepository

    @Before
    fun start() {
        folder.deleteRecursively()
        folder.mkdirs()
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(folder, "s.preferences_pb") })
    }

    @After
    fun stop() {
        scope.cancel()
        folder.deleteRecursively()
    }

    private fun certificates() = AssetCaBundle(program.certificates) { context.assets.open("cacert.pem") }

    private suspend fun updater(certificates: CaBundle = certificates()): YtDlpUpdater {
        settings.update { it.copy(engineAutoUpdate = false) }
        val releases = EngineReleases(OkHttpClient(), clock)
        return YtDlpUpdater(program, certificates, releases, EngineGate(), settings, dispatchers, clock) {}
    }

    private fun onDevice(block: suspend TestScope.() -> Unit) = runTest(timeout = 5.minutes, testBody = block)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    @Test
    fun TC_ENG_10_prints_a_version() = onDevice {
        val version = YtDlpEngine(program, updater(), EngineGate(), dispatchers).version()
        assertThat(version).isInstanceOf(Outcome.Ok::class.java)
        assertThat((version as Outcome.Ok).value).matches("[0-9]{4}\\.[0-9]{2}\\.[0-9]{2}.*")
    }

    @Test
    fun TC_SEC_7_certificates_are_ours_also_after_a_second_unpacking() = onDevice {
        val wanted = sha256(context.assets.open("cacert.pem").use { it.readBytes() })
        val updater = updater()
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Ok(Unit))
        assertThat(sha256(program.certificates.readBytes())).isEqualTo(wanted)
        program.certificates.writeText("the library's list")
        assertThat(updater.ensureReady()).isEqualTo(Outcome.Ok(Unit))
        assertThat(sha256(program.certificates.readBytes())).isEqualTo(wanted)
        assertThat(program.certificates.readText()).doesNotContain("emSign ECC Root CA - G3")
    }

    @Test
    fun TC_SEC_7_no_engine_call_without_certificates() = onDevice {
        val broken = AssetCaBundle(program.certificates) { throw IOException() }
        val notReady = Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY))
        assertThat(updater(broken).ensureReady()).isEqualTo(notReady)
        assertThat(YtDlpEngine(program, updater(broken), EngineGate(), dispatchers).version()).isEqualTo(notReady)
    }

    /** The rules for choosing files, on the real engine: every row of format-cases.json. */
    @Test
    fun TC_CMD_3_chooses_the_right_files() = onDevice {
        assertThat(updater().ensureReady()).isEqualTo(Outcome.Ok(Unit))
        fun text(name: String) = testAssets.open(name).use { it.readBytes().decodeToString() }
        val rows = Json.parseToJsonElement(text("format-cases.json")).jsonArray.map { it.jsonObject }
        assertThat(rows).hasSize(16)
        for (row in rows) {
            val file = File(folder, row.getValue("file").jsonPrimitive.content)
            if (!file.exists()) file.writeText(text(file.name))
            val quality = VideoQuality.valueOf(row.getValue("quality").jsonPrimitive.content)
            val platform = Platform.valueOf(row.getValue("platform").jsonPrimitive.content)
            val options = YtDlpCommands.download(DownloadRequest(1, "", platform, DownloadKind.VIDEO, quality, folder)) +
                listOf("--load-info-json", file.path, "--simulate", "--print", "%(format_id)s %(width)s %(height)s")
            val lines = runInterruptible(dispatchers.io) { program.run(options) }.trim().lines().map { it.split(" ") }
            val where = "${file.name} $quality"
            assertWithMessage(where).that(lines.map { it[0] }).isEqualTo(row.getValue("formats").jsonArray.map { it.jsonPrimitive.content })
            val side = row.getValue("shortSide").takeIf { it != JsonNull }?.jsonPrimitive?.int
            if (side != null) assertWithMessage(where).that(minOf(lines[0][1].toInt(), lines[0][2].toInt())).isEqualTo(side)
        }
    }

    /** The programs of this app that run the engine. An app sees only its own. */
    private fun enginesRunning(): Int = checkNotNull(File("/proc").listFiles()).count { entry ->
        entry.name.all(Char::isDigit) &&
            runCatching { File(entry, "cmdline").readText() }.getOrDefault("").contains("libpython.so")
    }

    @Test
    fun TC_JOB_18_cancelling_leaves_no_engine_behind() = onDevice {
        assertThat(updater().ensureReady()).isEqualTo(Outcome.Ok(Unit))
        MockWebServer().use { server ->
            val asked = CountDownLatch(1)
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    asked.countDown()
                    return MockResponse.Builder().body(Buffer().write(ByteArray(5_000_000)))
                        .throttleBody(50_000, 1, TimeUnit.SECONDS).build()
                }
            }
            server.start()
            val info = File(folder, "slow.info.json")
            info.writeText("""{"id":"a","title":"a","extractor":"youtube","formats":[{"format_id":"hd","ext":"mp4","url":"${server.url("/v")}"}]}""")
            val request = DownloadRequest(1, "", Platform.FACEBOOK, DownloadKind.VIDEO, VideoQuality.BEST, folder)
            val call = launch(dispatchers.io) {
                runInterruptible { program.run(YtDlpCommands.download(request) + listOf("--load-info-json", info.path)) }
            }
            runInterruptible(dispatchers.io) { assertThat(asked.await(60, TimeUnit.SECONDS)).isTrue() }
            assertThat(enginesRunning()).isEqualTo(1)
            call.cancelAndJoin()
            val gone = CountDownLatch(1)
            repeat(20) { if (enginesRunning() > 0) runInterruptible(dispatchers.io) { gone.await(100, TimeUnit.MILLISECONDS) } }
            assertThat(enginesRunning()).isEqualTo(0)
        }
    }
}
