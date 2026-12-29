package app.cliptiffin.engine

import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assert.assertThrows
import org.junit.Test

class EngineDetailsTest {

    private fun text(name: String) = checkNotNull(javaClass.getResource("/fixtures/$name")) { name }.readText()

    @Test
    fun `YouTube's answer`() {
        val details = EngineDetails.read(text("formats-portrait.info.json"), Platform.YOUTUBE)
        assertThat(details.id).isEqualTo("AAAAAAAAAAA")
        assertThat(details.durationMs).isEqualTo(60_000)
        assertThat(details.isLive).isFalse()
        assertThat(details.sizes[VideoQuality.P720]).isEqualTo(13_500_000)
    }

    @Test
    fun `Facebook's answer, with numbers that have a point and fields we don't know`() {
        val answer = """{"id":"100000000000001","title":"9.9K views | A title","uploader":"A page","description":"Words","duration":129.301,
            "thumbnail":"https://example.invalid/t.jpg","is_live":null,"live_status":null,"new_field":{"a":[1]},
            "formats":[{"format_id":"sd","ext":"mp4","filesize_approx":1048576.5},{"format_id":"hd","ext":"mp4","filesize":null,"height":null}]}"""
        val details = EngineDetails.read(answer, Platform.FACEBOOK)
        assertThat(details.durationMs).isEqualTo(129_301)
        assertThat(details.author).isEqualTo("A page")
        assertThat(details.description).isEqualTo("Words")
        assertThat(details.thumbnailUrl).isEqualTo("https://example.invalid/t.jpg")
        assertThat(details.sizes).containsExactly(VideoQuality.P480, 1_048_576L, VideoQuality.DATA_SAVER, 1_048_576L)
    }

    @Test
    fun `TC-META-2 almost nothing in the answer`() {
        val details = EngineDetails.read("""{"id":"AAAAAAAAAAA","formats":null,"duration":0}""", Platform.YOUTUBE)
        assertThat(details).isEqualTo(ClipDetails("AAAAAAAAAAA", null, null, null, null, null, isLive = false, sizes = emptyMap()))
    }

    @Test
    fun `live and announced videos are live`() {
        val cases = mapOf(
            """"is_live":true""" to true, """"live_status":"is_live"""" to true, """"live_status":"is_upcoming"""" to true,
            """"live_status":"was_live"""" to false, """"is_live":false,"live_status":"not_live"""" to false,
        )
        for ((field, live) in cases) {
            assertWithMessage(field).that(EngineDetails.read("""{"id":"a",$field}""", Platform.YOUTUBE).isLive).isEqualTo(live)
        }
    }

    @Test
    fun `sound in any form is noticed`() {
        assertThat(EngineDetails.hasSound(text("formats-landscape.info.json"))).isTrue()
        assertThat(EngineDetails.hasSound("""{"id":"a","formats":[{"format_id":"1","acodec":"none"},{"format_id":"2"}]}""")).isFalse()
    }

    @Test
    fun `something else is an exception`() {
        for (answer in listOf("", "null", "[]", "<html>", "{}")) {
            assertThrows(answer, kotlinx.serialization.SerializationException::class.java) { EngineDetails.read(answer, Platform.YOUTUBE) }
        }
    }
}
