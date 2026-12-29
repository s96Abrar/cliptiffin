package app.cliptiffin.fakes

import app.cliptiffin.engine.ReleaseVerifier
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okio.Buffer

/** yt-dlp's releases on a test server, signed with a key made here. [asked] holds the real addresses that were asked for. */
class FakeGitHub(private val clock: FakeClock) {

    class Files(var engine: ByteArray, var sums: ByteArray, var signature: ByteArray?) {
        var tellsLength = true
        var engineEffect: SocketEffect? = null
        var redirect: String? = null
    }

    private val server = MockWebServer()
    private val signer = TestSigner()
    private val listed = CopyOnWriteArrayList<String>()
    private val files = mutableMapOf<String, Files>()
    val asked = CopyOnWriteArrayList<String>()
    val headers = CopyOnWriteArrayList<Headers>()

    /** Set to answer these questions differently. */
    @Volatile var list: MockResponse? = null
    @Volatile var latest: MockResponse? = null

    /** Runs before every answer. */
    @Volatile var beforeAnswer: () -> Unit = {}

    val client = OkHttpClient.Builder().addInterceptor(RouteToMockServer(server)).build()

    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val address = checkNotNull(request.headers["X-Asked"])
                asked += address
                headers += request.headers
                beforeAnswer()
                return answer(address)
            }
        }
        server.start()
    }

    fun close() = server.close()

    fun isSigned(sums: ByteArray, signature: ByteArray) = ReleaseVerifier.verify(sums, signature, signer.key)

    fun sign(sums: ByteArray): ByteArray = signer.sign(sums)

    fun signedSums(vararg files: Pair<String, String>): ByteArray =
        files.joinToString("") { (name, text) -> "${sha256(text.toByteArray())}  $name\n" }.toByteArray()

    /** Adds a release whose engine is one that [FakeEngineProgram] can start. */
    fun release(
        tag: String,
        ageMs: Long = 0,
        date: String? = Instant.ofEpochMilli(clock.time - ageMs).toString(),
        extra: String = """"draft":false""",
        assets: List<String> = listOf("SHA2-256SUMS", "SHA2-256SUMS.sig", "yt-dlp", "yt-dlp.exe"),
        prints: String = tag,
    ): Files {
        val published = date?.let { "\"$it\"" } ?: "null"
        listed += """{"tag_name":"$tag","published_at":$published,$extra,"assets":[${assets.joinToString { """{"name":"$it","size":1}""" }}]}"""
        val sums = signedSums("yt-dlp" to "engine $prints", "yt-dlp.exe" to "another file")
        return Files("engine $prints".toByteArray(), sums, sign(sums)).also { files[tag] = it }
    }

    private fun answer(address: String): MockResponse {
        val url = address.toHttpUrl()
        val path = url.encodedPathSegments
        val notFound = MockResponse.Builder().code(404).build()
        return when {
            url.host == "api.github.com" -> list ?: MockResponse.Builder().body(listed.joinToString(",", "[", "]")).build()
            path.takeLast(2) == listOf("releases", "latest") -> latest ?: redirect("https://github.com/yt-dlp/yt-dlp/releases/tag/${files.keys.last()}")
            url.host == "github.com" && path.size == 6 -> {
                val release = files[path[4]] ?: return notFound
                redirect(release.redirect ?: "https://release-assets.githubusercontent.com/${path[4]}/${path[5]}")
            }
            url.host == "release-assets.githubusercontent.com" -> file(files.getValue(path[0]), path[1]) ?: notFound
            else -> notFound
        }
    }

    private fun file(release: Files, name: String): MockResponse? {
        val content = when (name) {
            "SHA2-256SUMS" -> release.sums
            "SHA2-256SUMS.sig" -> release.signature
            "yt-dlp" -> release.engine
            else -> null
        } ?: return null
        val body = Buffer().write(content)
        val answer = MockResponse.Builder().apply { if (release.tellsLength) body(body) else chunkedBody(body, 8_192) }
        if (name == "yt-dlp") release.engineEffect?.let(answer::onResponseBody)
        return answer.build()
    }

    private fun redirect(to: String) = MockResponse.Builder().code(302).setHeader("Location", to).build()

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
}
