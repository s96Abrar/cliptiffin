package app.cliptiffin.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuestionCardTest {

    @get:Rule
    val compose = createComposeRule()

    /** A content description would stand in for the words, and TalkBack would never read the body. */
    @Test
    fun `TC-A11Y-6 a question without its own announcement is read in full`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                QuestionCard("Tidy up after watching?", "Files are also removed from your gallery.", "Turn on", "Not now", {}, {})
            }
        }
        val node = compose.onNodeWithText("Files are also removed from your gallery.").fetchSemanticsNode()
        assertThat(node.config.getOrNull(SemanticsProperties.ContentDescription)).isNull()
    }
}
