package app.cliptiffin.ui.components

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextsTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(dhaka).toInstant().toEpochMilli()

    private fun saved(savedAt: String, now: String) = savedText(resources, at(savedAt), at(now), dhaka, Locale.US)

    @Test
    fun `lengths on a picture`() {
        assertThat(clockText(11_000).filter { it.isLetterOrDigit() || it == ':' }).isEqualTo("0:11")
        assertThat(clockText(478_000).filter { it.isLetterOrDigit() || it == ':' }).isEqualTo("7:58")
        assertThat(clockText(3_900_000).filter { it.isLetterOrDigit() || it == ':' }).isEqualTo("1:05:00")
    }

    @Test
    fun `TC-A11Y-6 lengths out loud`() {
        assertThat(spokenTime(resources, 11_000)).isEqualTo("11 seconds")
        assertThat(spokenTime(resources, 60_000)).isEqualTo("1 minute")
        assertThat(spokenTime(resources, 83_000)).isEqualTo("1 minute 23 seconds")
        assertThat(spokenTime(resources, 7_265_000)).isEqualTo("2 hours 1 minute")
        assertThat(spokenTime(resources, 0)).isEqualTo("0 seconds")
    }

    /** Days are counted in the phone's own time zone, not in periods of 24 hours. */
    @Test
    fun `when a clip was saved`() {
        assertThat(saved("2026-03-12T10:00:00", "2026-03-12T10:00:59")).isEqualTo("saved just now")
        assertThat(saved("2026-03-12T10:00:00", "2026-03-12T10:01:00")).isEqualTo("saved today")
        assertThat(saved("2026-03-11T23:59:00", "2026-03-12T00:05:00")).isEqualTo("saved yesterday")
        assertThat(saved("2026-03-06T10:00:00", "2026-03-12T10:00:00")).isEqualTo("saved Friday")
        assertThat(saved("2026-03-05T10:00:00", "2026-03-12T10:00:00")).isEqualTo("saved Mar 5, 2026")
    }
}
