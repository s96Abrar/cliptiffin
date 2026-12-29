package app.cliptiffin.ui.theme

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.RetryPolicy
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ErrorTextsTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    @Test
    fun `TC-ERR-2 every code has the resource named after it`() {
        val withoutShort = setOf(ErrorCode.NO_LINK, ErrorCode.UNSUPPORTED_SITE, ErrorCode.NOT_A_VIDEO, ErrorCode.BAD_FILE, ErrorCode.BAD_LIBRARY_FILE, ErrorCode.DELETE_FAILED)
        ErrorCode.entries.forEach { code ->
            val texts = code.texts()
            val key = "err_${code.name.lowercase()}"
            assertWithMessage("$code title").that(resources.getResourceEntryName(texts.title)).isEqualTo("${key}_title")
            assertWithMessage("$code body").that(texts.body?.let(resources::getResourceEntryName)).isEqualTo(if (code == ErrorCode.CANCELLED) null else "${key}_body")
            assertWithMessage("$code short").that(texts.short?.let(resources::getResourceEntryName)).isEqualTo(if (code in withoutShort) null else "${key}_short")
        }
    }

    @Test
    fun `TC-ERR-2 a code that never works again offers no retry`() {
        ErrorCode.entries.filter { it.retry == RetryPolicy.NEVER }.forEach {
            assertWithMessage("$it").that(it.texts().actions).containsNoneOf(ErrorAction.TRY_AGAIN, ErrorAction.TRY_NOW)
        }
    }

    @Test
    fun `TC-ERR-2 no text keeps an unfilled place`() {
        ErrorCode.entries.forEach { code ->
            val texts = code.texts()
            listOfNotNull(texts.title, texts.body, texts.short).forEach {
                assertWithMessage("$code").that(resources.getString(it, "YouTube", "14:30")).doesNotContain("%")
            }
        }
    }
}
