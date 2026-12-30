package app.cliptiffin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.cliptiffin.transcript.TranscriptLanguages
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The language sheet with more languages than fit on the screen (S-09). */
@RunWith(RobolectricTestRunner::class)
class SettingsSheetsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    /** Sixty codes: more rows than a phone shows at once. The last one is "af". */
    private val codes = listOf(
        "en", "bn", "hi", "ar", "fr", "es", "de", "it", "pt", "ru", "ja", "ko", "zh", "tr", "nl", "pl", "sv", "fi", "no", "da",
        "cs", "el", "he", "id", "ms", "th", "vi", "uk", "ro", "hu", "bg", "hr", "sk", "sl", "et", "lv", "lt", "ca", "eu", "gl",
        "is", "ga", "cy", "mt", "sq", "mk", "sr", "bs", "az", "ka", "hy", "kk", "uz", "fa", "ur", "ta", "te", "kn", "ml", "af",
    )

    private fun name(code: String) = TranscriptLanguages.nameOf(code, Locale.getDefault())

    @Test
    fun `TC-SET-1 the language sheet scrolls to the last language and gives it`() {
        var picked: String? = "bn"
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                LanguagePicker(picked, codes, onPick = { picked = it }, onClose = {})
            }
        }
        compose.onNodeWithText(name("af"), substring = false).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(name("af"), substring = false).performClick()
        compose.runOnIdle { assertThat(picked).isEqualTo("af") }
    }

    @Test
    fun `TC-SET-1 the chosen language can be seen after the list has scrolled`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                LanguagePicker("af", codes, onPick = {}, onClose = {})
            }
        }
        compose.onNodeWithText(name("af"), substring = false).performScrollTo().assertIsDisplayed().assertIsSelected()
    }
}
