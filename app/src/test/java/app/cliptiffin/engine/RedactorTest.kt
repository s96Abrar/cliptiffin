package app.cliptiffin.engine

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class RedactorTest {

    private val anyAddress = Regex("https?://|www\\.|\\.com|\\.be/|/data/|/storage/")

    @Test
    fun `TC-SEC-10 every row of error-cases keeps its words and loses its places`() {
        val rows = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/fixtures/error-cases.json")).readText()).jsonArray
        assertThat(rows).hasSize(33)
        for (row in rows) {
            val text = row.jsonObject.getValue("stderr").jsonPrimitive.content
            val clean = Redactor.redact(text)
            assertWithMessage(clean).that(anyAddress.containsMatchIn(clean)).isFalse()
            assertWithMessage("the code is still readable").that(YtDlpErrorMapper.map(clean)).isEqualTo(YtDlpErrorMapper.map(text))
        }
    }

    @Test
    fun `TC-SEC-10 links, ids, addresses and paths`() {
        val cases = mapOf(
            "ERROR: [youtube] dQw4w9WgXcQ: Video unavailable" to "ERROR: [youtube] <…>: Video unavailable",
            "ERROR: [youtube] -_aB3-9_xYz: Private video" to "ERROR: [youtube] <…>: Private video",
            "ERROR: [facebook] 100000000000001: No video found" to "ERROR: [facebook] <…>: No video found",
            "see https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1s, or" to "see <…> or",
            "HTTPSConnection(host='rr1---sn-abc.googlevideo.com', port=443)" to "HTTPSConnection(host='<…>', port=443)",
            "m.facebook.com/reel/1 and youtu.be/dQw4w9WgXcQ" to "<…> and <…>",
            "[Errno 28] No space left on device: '/data/user/0/app.cliptiffin/cache/work/7/media.137.mp4.part'" to
                "[Errno 28] No space left on device: '<…>'",
            "/storage/emulated/0/Movies/ClipTiffin/a b.mp4" to "<…> b.mp4",
            "from 192.168.0.12 port 443" to "from <…> port 443",
            "HTTP Error 429: Too Many Requests" to "HTTP Error 429: Too Many Requests",
            "yt-dlp 2026.12.12, 1/3, and/or" to "yt-dlp 2026.12.12, 1/3, and/or",
        )
        for ((text, clean) in cases) assertWithMessage(text).that(Redactor.redact(text)).isEqualTo(clean)
    }

    @Test(timeout = 2_000)
    fun `TC-SEC-10 a long odd text takes no time`() {
        for (piece in listOf("a", "a.", "a-", "/a", "1", "1.", "://", "https://", "[youtube] ")) Redactor.redact(piece.repeat(50_000))
    }
}
