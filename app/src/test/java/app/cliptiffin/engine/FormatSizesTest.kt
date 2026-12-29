package app.cliptiffin.engine

import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Test

class FormatSizesTest {

    private fun text(name: String) = checkNotNull(javaClass.getResource("/fixtures/$name")) { name }.readText()
    private fun JsonObject.string(name: String) = getValue(name).jsonPrimitive.content

    @Test
    fun `TC-CMD-2 every row of format-cases`() {
        val rows = Json.parseToJsonElement(text("format-cases.json")).jsonArray.map { it.jsonObject }
        assertThat(rows).hasSize(16)
        for (row in rows) {
            val platform = Platform.valueOf(row.string("platform"))
            val quality = VideoQuality.valueOf(row.string("quality"))
            val formats = EngineDetails.formats(text(row.string("file")))
            val chosen = FormatSizes.choose(platform, quality, formats)
            val name = "${row.string("file")} $quality"
            assertWithMessage(name).that(chosen.map { it.id })
                .isEqualTo(row.getValue("formats").jsonArray.map { it.jsonPrimitive.content })
            val side = chosen.first().let { listOfNotNull(it.width, it.height).minOrNull() }
            assertWithMessage(name).that(side).isEqualTo(row["shortSide"]?.takeIf { it != JsonNull }?.jsonPrimitive?.long?.toInt())
            assertWithMessage(name).that(FormatSizes.estimate(platform, formats)[quality])
                .isEqualTo(row["bytes"]?.takeIf { it != JsonNull }?.jsonPrimitive?.long)
        }
    }

    private fun picture(id: String, side: Int?, bytes: Long?, vcodec: String = "avc1.64001f", ext: String = "mp4") =
        FormatInfo(id, ext, vcodec, "none", side?.times(2), side, bytes)
    private val sound = FormatInfo("140", "m4a", "none", "mp4a.40.2", null, null, 10)

    @Test
    fun `TC-CMD-2 a size that is only half known is left out`() {
        val unknownSound = sound.copy(bytes = null)
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, listOf(picture("a", 720, 100), unknownSound))).isEmpty()
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, listOf(picture("a", 720, null), sound))).isEmpty()
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, listOf(picture("a", 720, 0), sound))).isEmpty()
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, emptyList())).isEmpty()
    }

    @Test
    fun `TC-CMD-2 a video without sound counts alone`() {
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, listOf(picture("a", 720, 100)))).hasSize(4)
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, listOf(picture("a", 720, 100)))[VideoQuality.BEST]).isEqualTo(100)
    }

    @Test
    fun `TC-CMD-2 other codecs, unknown heights and sound alone are not chosen`() {
        val formats = listOf(
            picture("av1", 720, 1, vcodec = "av01.0.05M.08"), picture("vp9", 720, 1, ext = "webm", vcodec = "vp9"),
            picture("odd", null, 1), sound,
        )
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, formats)).isEmpty()
    }

    /** Sizes and channels as in a real answer for a film with surround sound. */
    @Test
    fun `TC-CMD-2 surround sound is not chosen`() {
        val formats = listOf(
            picture("134", 360, 19_844_234),
            FormatInfo("140", "m4a", "none", "mp4a.40.2", null, null, 10_271_496, channels = 2),
            FormatInfo("258", "m4a", "none", "mp4a.40.2", null, null, 30_767_611, channels = 6),
            FormatInfo("328", "m4a", "none", "ec-3", null, null, 30_468_811, channels = 6),
        )
        assertThat(FormatSizes.estimate(Platform.YOUTUBE, formats)[VideoQuality.DATA_SAVER]).isEqualTo(19_844_234L + 10_271_496L)
    }

    @Test
    fun `TC-CMD-2 Facebook without hd and sd falls back to a whole file`() {
        val dash = FormatInfo("1v", "mp4", "av01", "none", 360, 640, 5)
        val whole = FormatInfo("0", "mp4", null, null, null, null, 9)
        assertThat(FormatSizes.estimate(Platform.FACEBOOK, listOf(whole, dash))[VideoQuality.BEST]).isEqualTo(9)
        assertThat(FormatSizes.estimate(Platform.FACEBOOK, listOf(dash))).isEmpty()
    }
}
