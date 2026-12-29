package app.cliptiffin.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

/** TC-SET-4 from the dialog's side: the word, the files that stay, and the working state. */
@RunWith(RobolectricTestRunner::class)
class DeleteEverythingDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val calls = mutableListOf<String>()

    private fun show(asking: Boolean, wipe: WipeUiState = WipeUiState.None) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                DeleteEverythingDialog(
                    asking = asking,
                    wipe = wipe,
                    onExport = { calls += "export" },
                    onDelete = { calls += "delete $it" },
                    onClose = { calls += "close" },
                )
            }
        }
    }

    /** What is in the sheet, without its window: a field in a window of its own never comes to rest in these tests. */
    private fun ask() = compose.setContent {
        ClipTiffinTheme(darkTheme = false, reducedMotion = true) { AskWordBody({ calls += "export" }, { calls += "delete" }, { calls += "close" }) }
    }

    @Test
    fun `TC-SET-4 only the exact word, with spaces at its ends forgiven, turns the button on`() {
        ask()
        val button = text(R.string.dlg_wipe_button)
        compose.onNode(hasSetTextAction()).performTextReplacement("delete")
        compose.onNodeWithText(button, substring = false).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("DELET")
        compose.onNodeWithText(button, substring = false).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement(" DELETE ")
        compose.onNodeWithText(button, substring = false).assertIsEnabled()
        compose.onNodeWithText(button, substring = false).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("delete") }
    }

    @Test
    fun `TC-SET-4 files that stay are said, Try again and Delete the rest are the two choices`() {
        show(asking = false, wipe = WipeUiState.FilesRemain(2))
        compose.onNodeWithText(text(R.string.dlg_wipe_rest_title)).assertIsDisplayed()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.dlg_wipe_rest_body, 2, 2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_try_again)).performClick()
        compose.onNodeWithText(text(R.string.dlg_wipe_rest_go)).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("delete false", "delete true").inOrder() }
    }

    @Test
    fun `while the files are deleted there is nothing to press`() {
        show(asking = false, wipe = WipeUiState.Working)
        compose.onNodeWithText(text(R.string.dlg_wipe_working)).assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `export first leaves the question open`() {
        ask()
        compose.onNodeWithText(text(R.string.dlg_wipe_export)).performClick()
        compose.onNodeWithText(text(R.string.dlg_wipe_title)).assertIsDisplayed()
        compose.runOnIdle { assertThat(calls).containsExactly("export") }
    }

    @Test
    fun `back with files left closes the dialog and keeps them listed`() {
        show(asking = false, wipe = WipeUiState.FilesRemain(1))
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertThat(calls).containsExactly("close") }
    }

    @Test
    fun `the question says what stays before the word is typed`() {
        ask()
        compose.onNodeWithText(text(R.string.dlg_wipe_stays)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.dlg_wipe_note)).assertIsDisplayed()
    }
}
