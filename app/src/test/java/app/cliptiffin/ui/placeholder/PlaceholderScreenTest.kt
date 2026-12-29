package app.cliptiffin.ui.placeholder

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.cliptiffin.testing.matchesScreenshot
import app.cliptiffin.ui.theme.ClipTiffinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceholderScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun light() = looksLike("placeholder-light", darkTheme = false)

    @Test
    fun dark() = looksLike("placeholder-dark", darkTheme = true)

    private fun looksLike(picture: String, darkTheme: Boolean) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = darkTheme) {
                PlaceholderScreen(version = "0.1.0 (42)")
            }
        }

        compose.onRoot().matchesScreenshot(picture)
    }
}
