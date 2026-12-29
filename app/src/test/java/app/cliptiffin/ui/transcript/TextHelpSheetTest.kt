package app.cliptiffin.ui.transcript

import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextHelpSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int) = context.getString(id)

    private var state by mutableStateOf<ServiceUiState>(ServiceUiState.Explain)
    private var fromSettings by mutableStateOf(false)
    private var actions by mutableStateOf(TextHelpActions())

    private fun body(state: ServiceUiState, fromSettings: Boolean = false, actions: TextHelpActions = TextHelpActions()) {
        this.state = state
        this.fromSettings = fromSettings
        this.actions = actions
        if (!shown) {
            shown = true
            compose.setContent {
                ClipTiffinTheme(darkTheme = false, reducedMotion = true) { TextHelpBody(state = this.state, fromSettings = this.fromSettings, actions = this.actions) }
            }
        }
    }

    private var shown = false

    private fun key(check: KeyCheck, opened: Boolean = true, clipboard: Boolean = false, ending: String = "") =
        ServiceUiState.EnterKey(opened = opened, clipboardHasText = clipboard, check = check, ending = ending)

    @Test
    fun `TC-TRN-8 step A offers the paste only when the clip can take one`() {
        body(ServiceUiState.Explain, actions = TextHelpActions(onPasteText = {}))
        compose.onNodeWithText(text(R.string.help_a_paste)).assertExists()
        compose.onNodeWithText(text(R.string.help_a_setup)).assertExists()
        compose.onNodeWithText(text(R.string.help_a_body)).assertExists()
    }

    @Test
    fun `TC-TRN-8 step A from Settings has no paste`() {
        body(ServiceUiState.Explain, fromSettings = true, actions = TextHelpActions(onPasteText = null))
        compose.onNodeWithText(text(R.string.help_a_paste)).assertDoesNotExist()
    }

    @Test
    fun `TC-TRN-8 every row of the table, and Agree only when the code works`() {
        // check, opened, clipboard, the line below the field (null: none), Agree on
        val rows = listOf(
            listOf(KeyCheck.EMPTY, false, false, null, false),
            listOf(KeyCheck.EMPTY, true, true, null, false),
            listOf(KeyCheck.CHECKING, true, false, R.string.help_b_checking, false),
            listOf(KeyCheck.WORKS, true, false, R.string.help_b_works, true),
            listOf(KeyCheck.WRONG_FORMAT, true, false, R.string.help_b_bad_format, false),
            listOf(KeyCheck.REJECTED, true, false, R.string.help_b_rejected, false),
            listOf(KeyCheck.NOT_REACHED, true, false, R.string.help_b_offline, false),
        )
        for (row in rows) {
            val check = row[0] as KeyCheck
            body(key(check, row[1] as Boolean, row[2] as Boolean))
            val line = row[3] as Int?
            if (line == null) {
                compose.onAllNodes(hasText(text(R.string.help_b_works)) or hasText(text(R.string.help_b_checking))).assertCountEquals(0)
            } else {
                compose.onNodeWithText(text(line)).assertExists()
            }
            val agree = compose.onNodeWithText(text(R.string.help_b_agree_get))
            if (row[4] as Boolean) agree.assertIsEnabled() else agree.assertIsNotEnabled()
        }
    }

    @Test
    fun `TC-TRN-8 from Settings the button says turn on`() {
        body(key(KeyCheck.WORKS), fromSettings = true)
        compose.onNodeWithText(text(R.string.help_b_agree_settings)).assertIsEnabled()
        compose.onNodeWithText(text(R.string.help_b_agree_get)).assertDoesNotExist()
    }

    @Test
    fun `TC-TRN-2 a working code shows only its last four characters`() {
        body(key(KeyCheck.WORKS, ending = "7Q2x"))
        compose.onNode(hasText("gsk_" + "•".repeat(12) + "7Q2x")).assertExists()
        compose.onAllNodes(hasText("gsk_not", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `TC-TRN-8 the consent is above Agree, and nothing is clickable between the terms and Agree`() {
        body(key(KeyCheck.WORKS))
        val consent = compose.onNodeWithText(text(R.string.help_b_consent)).fetchSemanticsNode().boundsInRoot
        val terms = compose.onNodeWithText(text(R.string.help_b_terms)).fetchSemanticsNode().boundsInRoot
        val agree = compose.onNodeWithText(text(R.string.help_b_agree_get)).fetchSemanticsNode().boundsInRoot
        assertThat(consent.top).isLessThan(agree.top)
        assertThat(terms.bottom).isAtMost(agree.top)
        val between = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }
            .filter { it.top >= terms.bottom && it.top < agree.top }
        assertThat(between).isEmpty()
    }

    @Test
    fun `TC-TRN-8 step A, the second button is as wide as the first`() {
        body(ServiceUiState.Explain, actions = TextHelpActions(onPasteText = {}))
        val main = compose.onNodeWithText(text(R.string.help_a_setup)).getUnclippedBoundsInRoot()
        val second = compose.onNodeWithText(text(R.string.help_a_paste)).getUnclippedBoundsInRoot()
        assertThat(second.left to second.right).isEqualTo(main.left to main.right)
    }

    @Test
    fun `TC-TRN-8 the data terms begin where the consent begins, and can be touched`() {
        body(key(KeyCheck.EMPTY))
        val consent = compose.onNodeWithText(text(R.string.help_b_consent), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val words = compose.onNodeWithText(text(R.string.help_b_terms), useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertThat(words.left.value).isWithin(0.5f).of(consent.left.value)
        compose.onNodeWithText(text(R.string.help_b_terms)).assertTouchHeightIsEqualTo(48.dp)
    }
}
