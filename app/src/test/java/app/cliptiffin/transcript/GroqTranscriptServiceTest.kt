package app.cliptiffin.transcript

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.fakes.FakeCipher
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.RouteToMockServer
import app.cliptiffin.testing.fixture
import app.cliptiffin.testing.until
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Everything against a server on this computer. The key is no real one, and nobody else is ever asked. */
class GroqTranscriptServiceTest {
    @get:Rule val folder = TemporaryFolder()
    private val inline = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val server = MockWebServer()
    private val route = RouteToMockServer(server)
    private val clock = FakeClock(time = 1_767_225_600_000)                 // 2026-01-01 00:00 UTC
    private val key = "gsk_not_a_real_key_1"
    private lateinit var keys: ServiceKeyStore
    private lateinit var service: GroqTranscriptService
    private lateinit var sound: File

    @Before
    fun start() {
        server.start()
        keys = ServiceKeyStore(PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "key.preferences_pb") }, FakeCipher(), inline)
        service = GroqTranscriptService(OkHttpClient.Builder().addInterceptor(route).build(), keys, inline, clock, answerMs = 1_500)
        sound = folder.newFile("speech.m4a").apply { writeText("SOUND") }
    }

    @After
    fun stop() {
        scope.cancel()
        server.close()
    }

    private fun Outcome<*>.code() = (this as? Outcome.Err)?.error?.code
    private suspend fun answer(response: MockResponse): Outcome<ServiceTranscript> {
        keys.write(key)
        server.enqueue(response)
        return service.transcribe(sound, null)
    }

    @Test
    fun `TC-TRN-1 exactly these parts, the key in the header only, and the expected lines`() = runTest {
        keys.write(key)
        server.enqueue(MockResponse(body = fixture("service-response.json")))
        server.enqueue(MockResponse(body = fixture("service-response.json")))

        val auto = (service.transcribe(sound, null) as Outcome.Ok).value
        assertThat(auto.segments).isEqualTo(expectedLines("service-response.expected.json"))
        assertThat(auto.language).isEqualTo("en")
        service.transcribe(sound, "bn-BD")

        for (language in listOf(null, "bn")) {
            val request = server.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.headers["X-Asked"]).isEqualTo("https://api.groq.com/openai/v1/audio/transcriptions")
            assertThat(request.headers["Authorization"]).isEqualTo("Bearer $key")
            val body = request.body!!.utf8()
            val parts = body.split("--" + request.headers["Content-Type"]!!.substringAfter("boundary=")).drop(1).dropLast(1).map { part ->
                part.trim().lines().filterNot { it.startsWith("Content-Length") || it.isEmpty() }.joinToString("|")
            }
            val wanted = listOfNotNull(
                "Content-Disposition: form-data; name=\"file\"; filename=\"audio.m4a\"|Content-Type: audio/mp4|SOUND",
                "Content-Disposition: form-data; name=\"model\"|whisper-large-v3-turbo",
                "Content-Disposition: form-data; name=\"response_format\"|verbose_json",
                "Content-Disposition: form-data; name=\"timestamp_granularities[]\"|segment",
                language?.let { "Content-Disposition: form-data; name=\"language\"|$it" },
            )
            assertThat(parts).containsExactlyElementsIn(wanted).inOrder()
            // Our name for the file, the key and the word ClipTiffin are nowhere else.
            assertThat(body + request.url + request.headers.filter { it.first != "Authorization" }).doesNotContainMatch("gsk_|speech|(?i)cliptiffin")
        }
    }

    @Test
    fun `TC-TRN-2 no key, no request, and a wrong shape is refused on the phone`() = runTest {
        assertThat(service.transcribe(sound, null).code()).isEqualTo(ErrorCode.SERVICE_KEY_NEEDED)
        for (wrong in listOf("", "gsk_", "sk_abcdefgh", "gsk_abc def", "gsk_abc\nX: y", "gsk_ключ", "gsk_" + "a_".repeat(200), " $key")) {
            assertWithMessage(wrong).that(service.checkKey(wrong).code()).isEqualTo(ErrorCode.SERVICE_KEY_REJECTED)
        }
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun `TC-TRN-2 the key check carries the key and nothing else`() = runTest {
        server.enqueue(MockResponse(body = "{\"data\":[]}"))
        assertThat(service.checkKey(key)).isEqualTo(Outcome.Ok(Unit))
        val request = server.takeRequest()
        assertThat(request.method).isEqualTo("GET")
        assertThat(request.headers["X-Asked"]).isEqualTo("https://api.groq.com/openai/v1/models")
        assertThat(request.headers["Authorization"]).isEqualTo("Bearer $key")
        assertThat(request.headers.names().map { it.lowercase() }).containsExactly("authorization", "x-asked", "host", "connection", "accept-encoding", "user-agent")

        for ((status, code) in listOf(401 to ErrorCode.SERVICE_KEY_REJECTED, 403 to ErrorCode.SERVICE_KEY_REJECTED, 500 to ErrorCode.TRANSCRIBE_FAILED, 429 to ErrorCode.SERVICE_LIMIT)) {
            server.enqueue(MockResponse(code = status))
            assertThat(service.checkKey(key).code()).isEqualTo(code)
        }
    }

    @Test
    fun `TC-TRN-3 every answer has its code`() = runTest {
        suspend fun check(response: MockResponse, code: ErrorCode, retryAt: Long? = null) {
            val error = (answer(response) as Outcome.Err).error
            assertWithMessage("${response.code}").that(error.code to error.retryAtMs).isEqualTo(code to retryAt)
            // Not one word of the service, which can name an account.
            assertThat(error.detail.orEmpty()).doesNotContain("org_")
        }
        val words = "{\"error\":{\"message\":\"Rate limit for org_123\"}}"
        fun later(value: String) = MockResponse(code = 429, headers = headersOf("Retry-After", value), body = words)
        val now = clock.now()
        check(MockResponse(code = 401, body = words), ErrorCode.SERVICE_KEY_REJECTED)
        check(MockResponse(code = 403), ErrorCode.SERVICE_KEY_REJECTED)
        check(MockResponse(code = 413), ErrorCode.TOO_LONG)
        check(later("90"), ErrorCode.SERVICE_LIMIT, now + 90_000)
        check(later("7.2"), ErrorCode.SERVICE_LIMIT, now + 7_200)
        check(later("Thu, 01 Jan 2026 00:10:00 GMT"), ErrorCode.SERVICE_LIMIT, now + 600_000)
        for (nonsense in listOf("soon", "-5", "0", "NaN", "Thu, 01 Jan 2015 00:10:00 GMT")) check(later(nonsense), ErrorCode.SERVICE_LIMIT, now + 3_600_000)
        check(later("999999999999"), ErrorCode.SERVICE_LIMIT, now + 86_400_000)
        check(MockResponse(code = 429), ErrorCode.SERVICE_LIMIT, now + 3_600_000)
        for (status in listOf(400, 404, 500, 503)) check(MockResponse(code = status, body = words), ErrorCode.TRANSCRIBE_FAILED)
        for (body in listOf("<html>Sign in to this Wi-Fi</html>", "", "{}", "[]", "{\"segments\":null}", "{\"segments\":[{\"start\":\"x\"}]}")) {
            check(MockResponse(body = body), ErrorCode.TRANSCRIBE_FAILED)
        }
    }

    @Test
    fun `TC-TRN-3 nothing is sent twice by itself`() = runTest {
        // "Come back at once" is an invitation that OkHttp would follow.
        assertThat(answer(MockResponse(code = 503, headers = headersOf("Retry-After", "0"))).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
        assertThat(answer(MockResponse(code = 408)).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
        assertThat(server.requestCount).isEqualTo(2)
        // The service has it all and says nothing: it may have counted it.
        assertThat(answer(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build()).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
        assertThat(answer(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
        assertThat(server.requestCount).isEqualTo(4)
    }

    @Test
    fun `TC-TRN-3 no connection is OFFLINE, tried twice, and a cut upload too`() = runTest {
        // More than the kernel's buffers on both ends can take in (about 10 MB). With less, a busy computer can have all of
        // it "sent" before the server cuts the line, and then the answer is rightly another one.
        sound.writeBytes(ByteArray(23_000_000))
        assertThat(answer(MockResponse.Builder().onRequestBody(SocketEffect.CloseSocket()).build()).code()).isEqualTo(ErrorCode.OFFLINE)
        assertThat(route.asked).hasSize(1)
        until { server.requestCount > 0 }                               // the server counts after it has cut the line
        assertThat(server.requestCount).isEqualTo(1)
        server.close()
        assertThat(service.transcribe(sound, null).code()).isEqualTo(ErrorCode.OFFLINE)
        assertThat(service.checkKey(key).code()).isEqualTo(ErrorCode.OFFLINE)
        assertThat(route.asked.map { it.host }.toSet()).containsExactly("api.groq.com")
    }

    @Test
    fun `a redirect never takes the key to another host`() = runTest {
        MockWebServer().use { other ->
            other.start()
            for (status in listOf(301, 302, 307, 308)) {
                val away = MockResponse(code = status, headers = headersOf("Location", other.url("/openai/v1/models").toString()))
                assertThat(answer(away).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
                server.enqueue(away)
                assertThat(service.checkKey(key)).isInstanceOf(Outcome.Err::class.java)
            }
            assertThat(other.requestCount).isEqualTo(0)
        }
    }

    @Test
    fun `a server with a certificate of its own gets nothing`() = runTest {
        val own = HandshakeCertificates.Builder().heldCertificate(HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()).build()
        MockWebServer().use { impostor ->
            impostor.useHttps(own.sslSocketFactory())
            impostor.start()
            keys.write(key)
            val fooled = GroqTranscriptService(OkHttpClient.Builder().addInterceptor(RouteToMockServer(impostor)).build(), keys, inline, clock)
            assertThat(fooled.checkKey(key).code()).isEqualTo(ErrorCode.OFFLINE)
            assertThat(fooled.transcribe(sound, null).code()).isEqualTo(ErrorCode.OFFLINE)
            assertThat(impostor.requestCount).isEqualTo(0)
        }
    }

    @Test
    fun `TC-TRN-4 music only`() = runTest {
        for (segments in listOf("[]", "[{\"start\":0,\"end\":3,\"text\":\"  \"}]")) {
            assertThat(answer(MockResponse(body = "{\"language\":\"English\",\"segments\":$segments}")).code()).isEqualTo(ErrorCode.NO_SPEECH)
        }
    }

    @Test
    fun `TC-TRN-5 a file of 25 MB is never sent`() = runTest {
        keys.write(key)
        sound.outputStream().use { it.channel.truncate(0); it.channel.write(java.nio.ByteBuffer.wrap(ByteArray(1)), 25_000_000L - 1) }
        assertThat(service.transcribe(sound, null).code()).isEqualTo(ErrorCode.TOO_LONG)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun `odd lines are put in order, and an endless answer is given up`() = runTest {
        val odd = "{\"language\":\"xx-none\",\"segments\":[{\"start\":5,\"end\":1,\"text\":\"b\"},{\"start\":-3,\"end\":1e300,\"text\":\"a\"}]}"
        val lines = (answer(MockResponse(body = odd)) as Outcome.Ok).value
        assertThat(lines.language).isNull()
        assertThat(lines.segments).containsExactly(Segment(0, 360_000_000, "a"), Segment(5000, 5000, "b")).inOrder()
        assertThat(answer(MockResponse(body = "{\"segments\":[" + " ".repeat(8_100_000) + "]}")).code()).isEqualTo(ErrorCode.TRANSCRIBE_FAILED)
    }

    @Test
    fun `TC-TRN-6 cancelling stops the request, while it is sent and while its answer trickles in`() = runTest {
        keys.write(key)
        val slow = MockResponse.Builder().body("{\"segments\":[" + " ".repeat(5_000) + "]}").throttleBody(1, 200, TimeUnit.MILLISECONDS).build()
        for (response in listOf(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build(), slow)) {
            server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = response }
            val work = launch(Dispatchers.Unconfined) { service.transcribe(sound, null) }
            assertThat(server.takeRequest(5, TimeUnit.SECONDS)).isNotNull()
            val before = System.nanoTime()
            work.cancelAndJoin()
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before)).isLessThan(1_000)
            assertThat(work.isCancelled).isTrue()
        }
    }

    @Test
    fun `languages by the names the service uses`() {
        val names = mapOf("English" to "en", "bengali" to "bn", "Hindi" to "hi", "arabic" to "ar", "Urdu" to "ur", "spanish" to "es", "ne" to "ne", " German " to "de")
        for ((name, code) in names) assertWithMessage(name).that(GroqTranscriptService.codeOf(name)).isEqualTo(code)
        for (name in listOf(null, "", "klingon")) assertThat(GroqTranscriptService.codeOf(name)).isNull()
    }

    @Test
    fun `no text of the app shows the key`() = runTest {
        val seen = listOf(service.toString(), keys.toString(), Outcome.Ok(Unit).toString(), AppError(ErrorCode.SERVICE_KEY_REJECTED).toString(), (answer(MockResponse(code = 401)) as Outcome.Err).toString())
        for (text in seen) assertThat(text).doesNotContain(key)
        assertThat(File(folder.root, "key.preferences_pb").readBytes().decodeToString()).doesNotContain(key)
    }

    @Test
    fun `TC-TRN-6 a note says that the sound went out, and only then`() = runTest {
        val note = File(sound.parentFile, TranscriptService.SENT)
        keys.write(key)
        server.close()
        assertThat(service.transcribe(sound, null).code()).isEqualTo(ErrorCode.OFFLINE)
        assertThat(note.exists()).isFalse()
    }

    @Test
    fun `TC-TRN-6 a note stands beside the sound while the answer is waited for`() = runTest {
        keys.write(key)
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
        val note = File(sound.parentFile, TranscriptService.SENT)
        val work = launch(Dispatchers.Unconfined) { service.transcribe(sound, null) }
        assertThat(server.takeRequest(5, TimeUnit.SECONDS)).isNotNull()
        until { note.exists() }
        work.cancelAndJoin()
        assertThat(note.exists()).isTrue()
    }
}
