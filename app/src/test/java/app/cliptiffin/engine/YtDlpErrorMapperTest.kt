package app.cliptiffin.engine

import app.cliptiffin.core.ErrorCode
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class YtDlpErrorMapperTest {

    @Test
    fun `TC-ERR-1 every row of error-cases`() {
        val rows = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/fixtures/error-cases.json")).readText()).jsonArray
        assertThat(rows).hasSize(33)
        for (row in rows.map { it.jsonObject }) {
            val stderr = row.getValue("stderr").jsonPrimitive.content
            val code = YtDlpErrorMapper.map(stderr)
            assertWithMessage(stderr).that(code.name).isEqualTo(row.getValue("code").jsonPrimitive.content)
            assertWithMessage(stderr).that(code.retry.name).isEqualTo(row.getValue("retry").jsonPrimitive.content)
        }
    }

    /** Texts found in the source of yt-dlp 2026.12.12 that the fixture doesn't have. */
    @Test
    fun `TC-ERR-1 more texts of yt-dlp`() {
        val cases = mapOf(
            // Says "this content isn't available" too, but it is over in an hour. PRIVATE_OR_REMOVED would never be retried.
            "ERROR: [youtube] AAAAAAAAAAA: Video unavailable. This content isn't available, try again later. The current session has " +
                "been rate-limited by YouTube for up to an hour. It is recommended to use `-t sleep`" to ErrorCode.RATE_LIMITED,
            "ERROR: [youtube] AAAAAAAAAAA: Please wait. YouTube is requiring a captcha challenge before playback" to ErrorCode.BOT_CHECK,
            "ERROR: [youtube] AAAAAAAAAAA: This video is private" to ErrorCode.PRIVATE_OR_REMOVED,
            "ERROR: [youtube] AAAAAAAAAAA: Join this channel to get access to members-only content like this video" to ErrorCode.LOGIN_REQUIRED,
            "ERROR: [facebook] 1: This video is not available from your location due to geo restriction" to ErrorCode.GEO_BLOCKED,
            "ERROR: unable to download video data: 1048576 bytes read, 9437184 more expected" to ErrorCode.OFFLINE,
            "ERROR: [youtube] AAAAAAAAAAA: Unable to download API page: ('Connection aborted.', RemoteDisconnected('Remote end closed " +
                "connection without response'))" to ErrorCode.OFFLINE,
            "ERROR: [youtube] AAAAAAAAAAA: Unable to download API page: <urlopen error [Errno 113] No route to host>" to ErrorCode.OFFLINE,
            "WARNING: ffmpeg-location /x/libffmpeg.so does not exist! Continuing without ffmpeg\nERROR: [youtube] AAAAAAAAAAA: Video unavailable" to
                ErrorCode.PRIVATE_OR_REMOVED,
            "WARNING: [youtube] HTTP Error 429: Too Many Requests\nERROR: something else" to ErrorCode.UNKNOWN,
            // Seen in the live check: YouTube refuses the machine and calls a public video unavailable.
            "WARNING: [youtube] Unable to download webpage: HTTP Error 429: Too Many Requests\nERROR: [youtube] AAAAAAAAAAA: Video unavailable" to
                ErrorCode.RATE_LIMITED,
            "WARNING: [youtube] HTTP Error 429: Too Many Requests\nERROR: [youtube] AAAAAAAAAAA: Private video. Sign in" to ErrorCode.RATE_LIMITED,
        )
        for ((stderr, code) in cases) assertWithMessage(stderr).that(YtDlpErrorMapper.map(stderr)).isEqualTo(code)
    }
}
