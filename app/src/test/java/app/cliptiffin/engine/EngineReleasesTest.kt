package app.cliptiffin.engine

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeGitHub
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val DAY = 86_400_000L

class EngineReleasesTest {

    @get:Rule val folder = TemporaryFolder()

    private val clock = FakeClock()
    private val site = FakeGitHub(clock)
    private lateinit var target: File

    @Before
    fun start() {
        site.start()
        target = File(folder.root, "yt-dlp.new")
    }

    @After fun stop() = site.close()

    private fun releases() = EngineReleases(site.client, clock, site::isSigned)

    private suspend fun refusal(block: suspend () -> Unit): UpdateRefused = try {
        block()
        fail("not refused")
        error("")
    } catch (e: UpdateRefused) {
        e
    }

    // ---- Which release ----

    @Test
    fun `TC-ENG-1 a release must be 3 days old, unless a site broke`() = runTest {
        site.release("2026.12.20", ageMs = 3 * DAY)
        site.release("2026.12.21", ageMs = 3 * DAY - 1)
        assertThat(releases().newest(3 * DAY)).isEqualTo("2026.12.20")
        assertThat(releases().newest(0)).isEqualTo("2026.12.21")
        assertThat(site.asked.first()).isEqualTo("https://api.github.com/repos/yt-dlp/yt-dlp/releases?per_page=10")
    }

    @Test
    fun `the highest version wins, not the first in the list`() = runTest {
        site.release("2026.9.30", ageMs = 4 * DAY)
        site.release("2026.10.2", ageMs = 9 * DAY)
        site.release("2026.10.2.1", ageMs = 8 * DAY)
        assertThat(releases().newest(0)).isEqualTo("2026.10.2.1")
    }

    @Test
    fun `releases that can't be used are passed over`() = runTest {
        site.release("2026.12.20", ageMs = 9 * DAY)
        site.release("2026.12.21", ageMs = 9 * DAY, extra = """"draft":true""")
        site.release("2026.12.22", ageMs = 9 * DAY, extra = """"prerelease":true""")
        site.release("2026.12.23", ageMs = 9 * DAY, assets = listOf("yt-dlp", "SHA2-256SUMS"))
        for (tag in listOf("nightly", "v2026.12.24", "2026.12.24/../../x", "2026.12.२४", "2026.12.24\\n", "")) site.release(tag, ageMs = 9 * DAY)
        assertThat(releases().newest(0)).isEqualTo("2026.12.20")
    }

    @Test
    fun `a missing, odd or future date counts as new`() = runTest {
        site.release("2026.12.20", ageMs = -DAY)
        site.release("2026.12.21", date = "soon")
        site.release("2026.12.22", date = null)
        assertThat(releases().newest(3 * DAY)).isNull()
        assertThat(releases().newest(0)).isEqualTo("2026.12.22")
    }

    @Test
    fun `an answer that isn't a list is a failure, not an answer`() = runTest {
        for (text in listOf("", "{}", "<html>", "[{}]", "[1]")) {
            site.list = MockResponse.Builder().body(text).build()
            assertWithMessage(text).that(refusal { releases().newest(0) }.isAnswer).isFalse()
        }
        site.list = MockResponse.Builder().body(Buffer().write(ByteArray(4_000_001) { ' '.code.toByte() })).build()
        assertThat(refusal { releases().newest(0) }.isAnswer).isTrue()
    }

    // ---- GitHub's limit for one address ----

    @Test
    fun `the web page helps when the list is refused and the age doesn't matter`() = runTest {
        site.release("2026.12.20", ageMs = 0)
        for (code in listOf(403, 429)) {
            site.list = MockResponse.Builder().code(code).build()
            assertThat(releases().newest(0)).isEqualTo("2026.12.20")
            val refused = refusal { releases().newest(3 * DAY) }
            assertThat(refused.code).isEqualTo(ErrorCode.RATE_LIMITED)
            assertThat(refused.isAnswer).isFalse()
        }
    }

    @Test
    fun `a page that sends elsewhere is no answer`() = runTest {
        site.list = MockResponse.Builder().code(403).build()
        for (location in listOf("https://github.com/login", "https://github.com/x/y/releases/tag/evil", null)) {
            site.latest = MockResponse.Builder().code(302).apply { location?.let { setHeader("Location", it) } }.build()
            assertThat(refusal { releases().newest(0) }.isAnswer).isFalse()
        }
        site.latest = MockResponse.Builder().code(403).build()
        assertThat(refusal { releases().newest(0) }.code).isEqualTo(ErrorCode.RATE_LIMITED)
    }

    // ---- The files ----

    @Test
    fun `a good release is fetched from the addresses of NET-4 only`() = runTest {
        site.release("2026.12.20")
        releases().fetch("2026.12.20", target)
        assertThat(target.readText()).isEqualTo("engine 2026.12.20")
        val folder = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.20"
        val files = "https://release-assets.githubusercontent.com/2026.12.20"
        assertThat(site.asked).containsExactly(
            "$folder/SHA2-256SUMS", "$files/SHA2-256SUMS", "$folder/SHA2-256SUMS.sig", "$files/SHA2-256SUMS.sig",
            "$folder/yt-dlp", "$files/yt-dlp",
        ).inOrder()
    }

    @Test
    fun `TC-ENG-8 the engine is not even asked for when its signature is wrong or missing`() = runTest {
        val bent = listOf<FakeGitHub.Files.() -> Unit>(
            { sums = sums + byteArrayOf('\n'.code.toByte()) },
            { signature = signature!!.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() } },
            { signature = signature!! + 0 },
            { signature = ByteArray(0) },
            { signature = null },
            { sums = site.signedSums("other-file" to "x").also { signature = site.sign(it) } },
            { sums = ByteArray(65_537).also { signature = site.sign(it) } },
            { signature = ByteArray(65_537) },
        )
        bent.forEachIndexed { index, change ->
            site.release("2026.12.20").change()
            assertWithMessage("$index").that(refusal { releases().fetch("2026.12.20", target) }.isAnswer).isTrue()
            assertWithMessage("$index").that(site.asked.none { it.endsWith("/yt-dlp") }).isTrue()
            assertThat(target.exists()).isFalse()
        }
    }

    @Test
    fun `TC-ENG-8 another file, extra bytes, a missing end`() = runTest {
        for (engine in listOf("engine 2026.12.19", "engine 2026.12.20 ", "engine 2026.12.2", "")) {
            site.release("2026.12.20").engine = engine.toByteArray()
            assertWithMessage(engine).that(refusal { releases().fetch("2026.12.20", target) }.isAnswer).isTrue()
        }
    }

    @Test
    fun `TC-ENG-8 an engine that is too big is not read to its end`() = runTest {
        for (told in listOf(true, false)) {
            val files = site.release("2026.12.20")
            files.engine = ByteArray(20_000_001)
            files.tellsLength = told
            assertThat(refusal { releases().fetch("2026.12.20", target) }.isAnswer).isTrue()
            assertThat(target.length()).isAtMost(20_000_000)
        }
    }

    @Test
    fun `redirects to other places are not followed`() = runTest {
        val elsewhere = listOf(
            "http://github.com/x", "https://example.invalid/x", "https://github.com.example.invalid/x", "https://github.com:8443/x",
            "https://user@github.com/x", "https://raw.githubusercontent.com/x", "https://127.0.0.1/x", "ftp://github.com/x", "",
        )
        for (address in elsewhere) {
            site.release("2026.12.20").redirect = address
            val before = site.asked.size
            refusal { releases().fetch("2026.12.20", target) }
            assertWithMessage(address).that(site.asked.drop(before).none { "github.com/yt-dlp/" !in it }).isTrue()
        }
    }

    @Test
    fun `a circle of redirects ends`() = runTest {
        site.release("2026.12.20").redirect = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.20/SHA2-256SUMS"
        assertThat(refusal { releases().fetch("2026.12.20", target) }.isAnswer).isTrue()
        assertThat(site.asked).hasSize(5)
    }

    @Test
    fun `a broken connection is an IOException`() = runTest {
        site.release("2026.12.20").engineEffect = SocketEffect.CloseSocket()
        try {
            releases().fetch("2026.12.20", target)
            fail()
        } catch (e: IOException) {
            assertThat(e).isNotInstanceOf(UpdateRefused::class.java)
        }
    }

    @Test
    fun `no cookies and nothing about the user is sent`() = runTest {
        site.release("2026.12.20")
        releases().newest(0)
        releases().fetch("2026.12.20", target)
        for (headers in site.headers) {
            assertThat(headers.names().map(String::lowercase)).containsNoneOf("cookie", "authorization", "referer")
            assertThat(headers["User-Agent"]).startsWith("okhttp/")
        }
    }
}
