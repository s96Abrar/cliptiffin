package app.cliptiffin.link

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.fakes.RouteToMockServer
import app.cliptiffin.testing.fixture
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Test

class OEmbedClientTest {
    private val inline = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val video = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    private suspend fun answer(response: MockResponse): BasicDetails? = MockWebServer().use { server ->
        server.start()
        server.enqueue(response)
        OEmbedClient(OkHttpClient.Builder().addInterceptor(RouteToMockServer(server)).build(), inline).details(video)
    }

    @Test
    fun `TC-META-1 every row of oembed-cases`() = runTest {
        Json.parseToJsonElement(fixture("oembed-cases.json")).jsonArray.map { it.jsonObject }.forEach { case ->
            val found = answer(MockResponse(code = case.getValue("status").jsonPrimitive.int, body = case.getValue("body").jsonPrimitive.content))
            val name = case.getValue("name").jsonPrimitive.content
            if (case["ignored"]?.jsonPrimitive?.boolean == true) {
                assertWithMessage(name).that(found).isNull()
            } else {
                assertWithMessage(name).that(found!!.title).isEqualTo(case["title"]?.jsonPrimitive?.contentOrNull)
                assertWithMessage(name).that(found.author).isEqualTo(case["author"]?.jsonPrimitive?.contentOrNull)
                // Never the address from the answer: only one we build ourselves is asked.
                assertWithMessage(name).that(found.thumbnailUrl).isEqualTo("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg")
            }
        }
    }

    @Test
    fun `asks one address with the link in it`() = runTest {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse(body = "{}"))
            val route = RouteToMockServer(server)
            OEmbedClient(OkHttpClient.Builder().addInterceptor(route).build(), inline).details(video)
            val asked = route.asked.single()
            assertThat(asked.isHttps).isTrue()
            assertThat(asked.host).isEqualTo("www.youtube.com")
            assertThat(asked.encodedPath).isEqualTo("/oembed")
            assertThat(asked.queryParameterNames).containsExactly("format", "url")
            assertThat(asked.queryParameter("url")).isEqualTo(video)
        }
    }

    @Test
    fun `odd answers count as none`() = runTest {
        val text = "x".repeat(200_001)
        assertThat(answer(MockResponse(body = """{"title":"$text"}"""))).isNull()
        assertThat(answer(MockResponse(body = "[1]"))).isNull()
        assertThat(answer(MockResponse(code = 302, headers = okhttp3.Headers.headersOf("Location", "https://example.com/")))).isNull()
        assertThat(answer(MockResponse(body = """{"title":5,"author_name":" "}"""))).isEqualTo(BasicDetails(null, null, OEmbedClient.pictures(video).first()))
    }

    @Test
    fun `no answer at all is an IOException`() = runTest {
        val server = MockWebServer().apply { start() }
        val client = OEmbedClient(OkHttpClient.Builder().addInterceptor(RouteToMockServer(server)).build(), inline)
        server.close()
        val error = runCatching { client.details(video) }.exceptionOrNull()
        assertThat(error).isInstanceOf(IOException::class.java)
    }

    @Test
    fun `pictures of a video`() {
        assertThat(OEmbedClient.pictures(video)).containsExactly("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg", "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg").inOrder()
        assertThat(OEmbedClient.pictures("nothing")).isEmpty()
        assertThat(OEmbedClient.pictures("https://www.youtube.com/")).isEmpty()
    }
}
