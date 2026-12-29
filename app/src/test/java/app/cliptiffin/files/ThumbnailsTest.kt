package app.cliptiffin.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.fakes.RouteToMockServer
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThumbnailsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val inline = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val server = MockWebServer()
    private lateinit var route: RouteToMockServer
    private lateinit var thumbnails: Thumbnails
    private val address = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg"

    @Before
    fun start() {
        server.start()
        route = RouteToMockServer(server)
        thumbnails = Thumbnails(context, OkHttpClient.Builder().addInterceptor(route).build(), inline)
    }

    @After
    fun stop() = server.close()

    private fun picture(width: Int, height: Int, color: Int): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun bytes(body: ByteArray, code: Int = 200) = MockResponse.Builder().code(code).body(Buffer().write(body)).build()

    private fun stored() = File(context.filesDir, "thumbs").list().orEmpty().toList()

    @Test
    fun `TC-META-1 keeps a small copy with its size and colour`() = runTest {
        server.enqueue(bytes(picture(2_560, 1_440, Color.rgb(200, 40, 30))))
        val kept = thumbnails.fetch(7, listOf(address))!!
        assertThat(kept.width to kept.height).isEqualTo(1_280 to 720)
        assertThat(kept.path).matches("thumbs/7-[0-9a-f]{8}\\.jpg")
        assertThat(stored()).containsExactly(kept.path.removePrefix("thumbs/"))
        assertThat(Color.red(kept.averageColor)).isIn(196..204)
        assertThat(Color.alpha(kept.averageColor)).isEqualTo(255)
        assertThat(BitmapFactory.decodeFile(File(context.filesDir, kept.path).path).width).isEqualTo(1_280)
        thumbnails.delete(kept.path)
        assertThat(stored()).isEmpty()
    }

    @Test
    fun `TC-META-3 the second address when the first has none`() = runTest {
        server.enqueue(MockResponse(code = 404))
        server.enqueue(bytes(picture(320, 180, Color.BLUE)))
        assertThat(thumbnails.fetch(7, listOf(address, address.replace("hq720", "mqdefault")))!!.width).isEqualTo(320)
    }

    @Test
    fun `TC-META-3 404, 6 MB with and without a length, and no picture at all`() = runTest {
        listOf(
            MockResponse(code = 404), bytes(ByteArray(6_000_000)),
            MockResponse.Builder().chunkedBody(Buffer().write(ByteArray(6_000_000)), 65_536).build(), bytes("not a picture".toByteArray()),
        ).forEach {
            server.enqueue(it)
            assertThat(thumbnails.fetch(7, listOf(address))).isNull()
        }
        assertThat(stored()).isEmpty()
    }

    // The 6 MB of zeros above are no picture either way. This one is a good picture with 6 MB behind it.
    @Test
    fun `TC-META-3 the size limit holds for a good picture too, and for one with huge sides`() = runTest {
        val padded = picture(320, 180, Color.BLUE) + ByteArray(6_000_000)
        server.enqueue(MockResponse.Builder().chunkedBody(Buffer().write(padded), 65_536).build())
        assertThat(thumbnails.fetch(7, listOf(address))).isNull()
        server.enqueue(bytes(picture(20_001, 2, Color.BLUE)))
        assertThat(thumbnails.fetch(7, listOf(address))).isNull()
        assertThat(stored()).isEmpty()
    }

    @Test
    fun `TC-META-3 only the sites' picture hosts, also after a redirect`() = runTest {
        assertThat(thumbnails.fetch(7, listOf("https://example.com/a.jpg", "file:///sdcard/a.jpg", "nothing"))).isNull()
        assertThat(route.asked).isEmpty()
        server.enqueue(MockResponse(code = 302, headers = headersOf("Location", "https://example.com/a.jpg")))
        assertThat(thumbnails.fetch(7, listOf(address))).isNull()
        assertThat(route.asked).hasSize(1)
        repeat(3) { server.enqueue(MockResponse(code = 302, headers = headersOf("Location", "/next$it.jpg"))) }
        assertThat(thumbnails.fetch(7, listOf(address))).isNull()
        assertThat(route.asked).hasSize(4)
    }

    @Test
    fun `which addresses may be asked`() {
        mapOf(
            "https://i.ytimg.com/a" to true, "https://i9.ytimg.com/a" to true, "https://scontent.xx.fbcdn.net/" to true, "http://i.ytimg.com/a" to false,
            "https://i.ytimg.com:8443/a" to false, "https://me@i.ytimg.com/a" to false, "https://ytimg.com.evil.example/a" to false, "https://evilytimg.com/a" to false,
            "https://10.0.0.1/a" to false, "https://fbcdn.net.evil.example" to false, "https://evilfbcdn.net" to false,
        ).forEach { (address, may) -> assertWithMessage(address).that(Thumbnails.mayFetch(address.toHttpUrl())).isEqualTo(may) }
    }

    @Test
    fun `delete keeps to its own folder`() = runTest {
        val other = File(context.filesDir, "keep.txt").apply { writeText("x") }
        thumbnails.delete("keep.txt")
        thumbnails.delete("thumbs/../keep.txt")
        assertThat(other.exists()).isTrue()
    }
}
