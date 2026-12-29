package app.cliptiffin.ui.transcript

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddTextSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int) = context.getString(id)

    private val field = TextFieldState()
    private var state by mutableStateOf(AddTextUiState())
    private val replies = mutableListOf<Boolean>()
    private var shown = false

    private fun sheet(new: AddTextUiState) {
        state = new
        if (!shown) {
            shown = true
            compose.setContent {
                ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                    AddTextSheet(field, state, onPaste = {}, onPick = {}, onSave = {}, onEdited = {}, onReplace = { replies += it }, onClose = {})
                }
            }
        }
    }

    @Test
    fun `S-12 add text, an empty text says so under the field`() {
        sheet(AddTextUiState(problem = AddTextProblem.EMPTY))
        compose.onNodeWithText(text(R.string.addtext_empty)).assertExists()
    }

    @Test
    fun `S-12 add text, a file that can't be read says why under the field`() {
        sheet(AddTextUiState(problem = AddTextProblem.BAD_FILE))
        compose.onNodeWithText(text(R.string.err_bad_file_title) + ". " + text(R.string.err_bad_file_body)).assertExists()
    }

    @Test
    fun `S-12 add text, asks before a text is replaced, and both answers reach the screen`() {
        sheet(AddTextUiState(askReplace = true))
        compose.onNodeWithText(text(R.string.dlg_replace_text_title)).assertExists()
        compose.onNodeWithText(text(R.string.dlg_replace_text_button)).performClick()
        assertThat(replies).containsExactly(true)
    }

    @Test
    fun `S-12 add text, cancel keeps the old text`() {
        sheet(AddTextUiState(askReplace = true))
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertThat(replies).containsExactly(false)
    }

    @Test
    fun `S-12 add text, the two buttons are equally wide`() {
        sheet(AddTextUiState())
        val save = compose.onNodeWithText(text(R.string.addtext_save)).getUnclippedBoundsInRoot()
        val pick = compose.onNodeWithText(text(R.string.addtext_pick)).getUnclippedBoundsInRoot()
        assertThat(pick.right - pick.left).isEqualTo(save.right - save.left)
    }
}
