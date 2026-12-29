package app.cliptiffin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.data.LicencePart
import app.cliptiffin.data.Licences
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import android.content.Context

/** S-10a and S-10b, with the licences that are really shipped. */
@RunWith(RobolectricTestRunner::class)
class LicencesScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val licences = Licences(context.assets, AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined))
    private val parts: List<LicencePart> by lazy { read { licences.parts() } }

    /** Reads a suspending value for a test's set-up: the value is kept, the test scheduler runs the read to its end. */
    private fun <T> read(block: suspend () -> T): T {
        var value: T? = null
        runTest { value = block() }
        return checkNotNull(value)
    }

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private fun title(part: LicencePart) = part.version?.let { context.getString(R.string.licence_part, part.name, it) } ?: part.name

    @Test
    fun `TC-SET-6 every part can be scrolled to, and a tap gives it`() {
        val opened = mutableListOf<String>()
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                LicencesScreen(parts, onOpen = { opened += it }, onBack = {})
            }
        }
        for (part in parts) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title(part)) and hasClickAction())
            compose.onNode(hasText(title(part)) and hasClickAction()).performClick()
        }
        compose.runOnIdle { assertThat(opened).containsExactlyElementsIn(parts.map { it.name }).inOrder() }
    }

    @Test
    fun `TC-SET-6 a part shows its licence, its first line of text, and the button gives its address`() {
        val part = parts.first { it.name == "ClipTiffin" }
        val firstLine = read { licences.lines(part) }.first { it.isNotBlank() }
        var projectTaps = 0
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                LicenceScreen(part, read { licences.lines(part) }, onProject = { projectTaps++ }, onBack = {})
            }
        }
        compose.onNodeWithText(part.licence, substring = false).assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(firstLine, substring = false))
        compose.onNodeWithText(firstLine, substring = false).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.licence_open_project)).performClick()
        compose.runOnIdle { assertThat(projectTaps).isEqualTo(1) }
    }
}
