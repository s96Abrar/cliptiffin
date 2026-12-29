package app.cliptiffin.link

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.fakes.RouteToMockServer
import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.FilterInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.net.SocketFactory
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.Buffer
import org.junit.After
import org.junit.Test
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import kotlin.time.Duration.Companion.seconds

class LinkResolverTest {
    private val pool = Executors.newFixedThreadPool(8).asCoroutineDispatcher()
    private val inline = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val facebookHosts = setOf("www.facebook.com", "m.facebook.com", "fb.watch")

    @After
    fun close() {
        pool.close()
    }

    private fun clientWith(route: RouteToMockServer) = OkHttpClient.Builder().addInterceptor(route).build()

    private fun MockWebServer.hop(status: Int, location: String?): MockResponse =
        MockResponse.Builder().code(status).apply { if (location != null) addHeader("Location", location) }.build()

    private fun startLink(start: String) = (LinkParser.parse(start) as Outcome.Ok).value

    private val rows = Json.parseToJsonElement(fixture("redirect-cases.json")).jsonArray.map { it.jsonObject }

    @Test
    fun `TC-RES-1 every row of redirect-cases`() = runTest {
        assertThat(rows).hasSize(19)
        for (row in rows) {
            val name = row.getValue("name").jsonPrimitive.content
            val start = row.getValue("start").jsonPrimitive.content
            MockWebServer().use { server ->
                for (hop in row.getValue("hops").jsonArray.map { it.jsonObject }) {
                    server.enqueue(server.hop(hop.getValue("status").jsonPrimitive.int, hop["location"]?.jsonPrimitive?.contentOrNull))
                }
                server.start()
                val route = RouteToMockServer(server)
                val result = LinkResolver(clientWith(route), inline).resolve(startLink(start))
                assertWithMessage(name).that(server.requestCount).isEqualTo(row.getValue("requests").jsonPrimitive.int)
                val expected = row["expected"]?.jsonObject
                if (expected != null) {
                    val value = (result as? Outcome.Ok)?.value ?: error("$name: $result")
                    assertWithMessage(name).that(value.mediaKey).isEqualTo(expected.getValue("mediaKey").jsonPrimitive.content)
                    assertWithMessage(name).that(value.canonicalUrl).isEqualTo(expected.getValue("canonicalUrl").jsonPrimitive.content)
                    assertWithMessage(name).that(value.originalUrl).isEqualTo(start)
                    assertWithMessage(name).that(value.needsResolve).isFalse()
                } else {
                    val code = (result as? Outcome.Err)?.error?.code ?: error("$name: $result")
                    assertWithMessage(name).that(code.name).isEqualTo(row.getValue("error").jsonPrimitive.content)
                }
            }
        }
    }

    @Test
    fun `TC-RES-2 no other host is ever asked`() = runTest {
        for (row in rows) {
            MockWebServer().use { server ->
                for (hop in row.getValue("hops").jsonArray.map { it.jsonObject }) {
                    server.enqueue(server.hop(hop.getValue("status").jsonPrimitive.int, hop["location"]?.jsonPrimitive?.contentOrNull))
                }
                server.start()
                val route = RouteToMockServer(server)
                LinkResolver(clientWith(route), inline).resolve(startLink(row.getValue("start").jsonPrimitive.content))
                assertThat(route.asked).isNotEmpty()
                for (asked in route.asked) {
                    assertWithMessage(asked.toString()).that(asked.isHttps).isTrue()
                    assertWithMessage(asked.toString()).that(asked.host in facebookHosts).isTrue()
                    assertWithMessage(asked.toString()).that(asked.port).isEqualTo(443)
                }
            }
        }
    }

    @Test
    fun `TC-RES-2 tricks in Location`() = runTest {
        val tricks = listOf(
            "https://www.facebook.com:8443/x", "https://evil@www.facebook.com/x", "//evil.example/reel/1",
            "intent://www.facebook.com/#Intent;end", "fb://reel/1", "https://facebook.com.evil.example/",
            "https://localhost/", "https://[::1]/", "https://www.facebook.com%2eevil.example/",
            "\\\\evil.example\\reel\\1", "http://www.facebook.com/reel/1",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        )
        for (trick in tricks) {
            MockWebServer().use { server ->
                server.enqueue(server.hop(302, trick))
                server.start()
                val result = LinkResolver(clientWith(RouteToMockServer(server)), inline)
                    .resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
                assertWithMessage(trick).that((result as Outcome.Err).error.code).isEqualTo(ErrorCode.UNKNOWN)
                assertWithMessage(trick).that(server.requestCount).isEqualTo(1)
            }
        }
    }

    @Test
    fun `TC-RES-2 sign-in page naming something else`() = runTest {
        val nexts = listOf(
            "https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3DdQw4w9WgXcQ", "%2Freel%2F1", "https%3A%2F%2Fwww.facebook.com%2Fshare%2Fr%2Fabc%2F",
        )
        for (next in nexts) {
            MockWebServer().use { server ->
                server.enqueue(server.hop(302, "https://www.facebook.com/login/?next=$next"))
                server.start()
                val result = LinkResolver(clientWith(RouteToMockServer(server)), inline)
                    .resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
                assertWithMessage(next).that((result as Outcome.Err).error.code).isEqualTo(ErrorCode.LOGIN_REQUIRED)
            }
        }
    }

    @Test
    fun `TC-RES-1 no cookies`() = runTest {
        val jar = object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit
            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                listOf(Cookie.Builder().name("sid").value("1").domain(url.host).build())
        }
        MockWebServer().use { server ->
            server.enqueue(server.hop(302, "https://www.facebook.com/reel/1195289147628387/"))
            server.start()
            val client = OkHttpClient.Builder().cookieJar(jar).addInterceptor(RouteToMockServer(server)).build()
            LinkResolver(client, inline).resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
            assertThat(server.requestCount).isEqualTo(1)
            assertThat(server.takeRequest().headers["Cookie"]).isNull()
        }
    }

    @Test
    fun `TC-RES-2 the body is not read`() = runTest {
        val read = AtomicLong()
        MockWebServer().use { server ->
            for (location in listOf("https://m.facebook.com/share/r/1AbCdEfGhI/", "https://m.facebook.com/reel/1195289147628387/")) {
                server.enqueue(
                    MockResponse.Builder().code(302).addHeader("Location", location)
                        .body(Buffer().write(ByteArray(50_000_000))).build(),
                )
            }
            server.start()
            val client = OkHttpClient.Builder().socketFactory(CountingSocketFactory(read)).addInterceptor(RouteToMockServer(server)).build()
            val result = LinkResolver(client, inline).resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
            assertThat(result).isInstanceOf(Outcome.Ok::class.java)
        }
        assertThat(read.get()).isLessThan(200_000L)
    }

    @Test
    fun `TC-RES-6 timeout`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(302).headersDelay(20, TimeUnit.SECONDS).build())
            server.start()
            val result = LinkResolver(clientWith(RouteToMockServer(server)), inline)
                .resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
            assertThat((result as Outcome.Err).error.code).isEqualTo(ErrorCode.OFFLINE)
        }
    }

    @Test
    fun `TC-RES-6 connection closed twice is offline`() = runTest {
        MockWebServer().use { server ->
            repeat(2) {
                server.enqueue(MockResponse.Builder().code(302).onRequestStart(SocketEffect.CloseSocket()).build())
            }
            server.start()
            val result = LinkResolver(clientWith(RouteToMockServer(server)), inline)
                .resolve(startLink("https://www.facebook.com/share/r/1AbCdEfGhI/"))
            assertThat((result as Outcome.Err).error.code).isEqualTo(ErrorCode.OFFLINE)
        }
    }

    @Test
    fun `TC-RES-6 cancelling stops the request`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(302).headersDelay(8, TimeUnit.SECONDS).build())
            server.start()
            val real = AppDispatchers(Dispatchers.Unconfined, pool, pool)
            val resolver = LinkResolver(clientWith(RouteToMockServer(server)), real)
            val link = startLink("https://www.facebook.com/share/r/1AbCdEfGhI/")
            val job = kotlinx.coroutines.CoroutineScope(pool).launch { resolver.resolve(link) }
            server.takeRequest(10, TimeUnit.SECONDS)
            val started = TimeSource.Monotonic.markNow()
            job.cancelAndJoin()
            assertThat(started.elapsedNow() < 2.seconds).isTrue()
        }
    }

    /** Counts the bytes that the client reads from its sockets. */
    private class CountingSocketFactory(private val read: AtomicLong) : SocketFactory() {
        override fun createSocket(): Socket = object : Socket() {
            override fun getInputStream(): InputStream = object : FilterInputStream(super.getInputStream()) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val count = super.read(b, off, len)
                    if (count > 0) read.addAndGet(count.toLong())
                    return count
                }
            }
        }

        override fun createSocket(host: String?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int, localHost: InetAddress?, localPort: Int): Socket = throw UnsupportedOperationException()
    }
}
