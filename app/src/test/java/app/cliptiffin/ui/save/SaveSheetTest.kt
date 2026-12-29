package app.cliptiffin.ui.save

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.WatchState
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SaveSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private var state by mutableStateOf<SaveUiState>(SaveUiState.Saving)
    private var closed = 0
    private val asked = mutableListOf<String>()
    private val actions = SaveActions({ asked += "name $it" }, { asked += "open $it" }, { asked += "again $it" }, { closed++ })
    private val done = SaveUiState.Done(Samples.ridge, alreadySaved = false, firstEver = false, offline = false)

    private fun overlay(noLinkText: String? = null) = compose.setContent {
        ClipTiffinTheme(darkTheme = false, reducedMotion = true) { SaveOverlay(state, actions, noLinkText) }
    }

    private fun tapOutside() = compose.onRoot().performTouchInput { click(Offset(width / 2f, 40f)) }

    @Test
    fun `TC-SAVE-8 closes by itself after about four seconds`() {
        compose.mainClock.autoAdvance = false
        state = done
        overlay()
        compose.mainClock.advanceTimeBy(3_500)
        compose.onNodeWithContentDescription("Saved. Three days walking the ridge trail").assertIsDisplayed()
        assertThat(closed).isEqualTo(0)
        compose.mainClock.advanceTimeBy(1_000)
        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun `TC-SAVE-8 stays while a name is typed`() {
        compose.mainClock.autoAdvance = false
        state = done
        overlay()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Rename").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(20_000)
        assertThat(closed).isEqualTo(0)
        compose.onNode(hasSetTextAction()).performTextReplacement("Ridge")
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Save name").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        assertThat(asked).containsExactly("name Ridge")
    }

    @Test
    fun `TC-SAVE-8 stays with an error, and a tap outside closes it`() {
        compose.mainClock.autoAdvance = false
        state = SaveUiState.Rejected(ErrorCode.UNSUPPORTED_SITE)
        overlay()
        compose.mainClock.advanceTimeBy(30_000)
        assertThat(closed).isEqualTo(0)
        compose.onAllNodesWithText("Open").assertCountEquals(0)
        tapOutside()
        compose.mainClock.advanceTimeBy(500)
        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun `back closes the sheet`() {
        state = SaveUiState.Rejected(ErrorCode.NO_LINK)
        overlay()
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertThat(closed).isEqualTo(1) }
    }

    @Test
    fun `nothing is shown while it saves, unless it takes long`() {
        compose.mainClock.autoAdvance = false
        overlay()
        compose.mainClock.advanceTimeBy(200)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).assertCountEquals(0)
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)).assertCountEquals(1)
    }

    @Test
    fun `TC-WCH-4 a watched clip offers Watch again`() {
        compose.mainClock.autoAdvance = false
        state = done.copy(clip = Samples.ridge.copy(watchState = WatchState.WATCHED), alreadySaved = true)
        overlay()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("Already saved, and you’ve watched it. Three days walking the ridge trail").assertExists()
        compose.onAllNodesWithText("Open").assertCountEquals(0)
        compose.onNodeWithText("Watch again").performClick()
        compose.mainClock.advanceTimeBy(100)
        assertThat(asked).containsExactly("again 2")
    }

    @Test
    fun `TC-SAVE-11 the shortcut has its own words`() {
        compose.mainClock.autoAdvance = false
        state = SaveUiState.Rejected(ErrorCode.NO_LINK)
        overlay("No link copied. Copy one, then try again.")
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("No link copied. Copy one, then try again.").assertIsDisplayed()
    }

    @Test
    fun `TC-A11Y-2 buttons are large enough to touch`() {
        compose.mainClock.autoAdvance = false
        state = done
        overlay()
        compose.mainClock.advanceTimeBy(100)
        listOf("Rename", "Done", "Open").forEach { compose.onNode(hasText(it) and hasClickAction()).assertHeightIsAtLeast(48.dp) }
    }

    // --- S-13 ---

    private fun copied(text: String) =
        compose.activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text))

    private fun addLink() {
        state = SaveUiState.Saving
        compose.setContent { ClipTiffinTheme(darkTheme = false, reducedMotion = true) { AddLinkBody(state, { asked += "save $it" }, { state = SaveUiState.Saving }, actions) } }
    }

    @Test
    fun `TC-SAVE-6 the clipboard is read when Paste is tapped, not before`() {
        copied("https://youtu.be/dQw4w9WgXcQ")
        addLink()
        compose.onAllNodesWithText("https://youtu.be/dQw4w9WgXcQ").assertCountEquals(0)
        compose.onNodeWithText("Paste").performClick()
        compose.onNodeWithText("https://youtu.be/dQw4w9WgXcQ").assertIsDisplayed()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("save https://youtu.be/dQw4w9WgXcQ") }
    }

    @Test
    fun `TC-SAVE-7 a bad link keeps the text and says why`() {
        addLink()
        compose.onNode(hasSetTextAction()).performTextReplacement("https://vimeo.com/1")
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { state = SaveUiState.Rejected(ErrorCode.UNSUPPORTED_SITE) }
        compose.onNodeWithText("https://vimeo.com/1").assertIsDisplayed()
        compose.onNodeWithText("Only YouTube and Facebook for now", substring = true).assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("https://vimeo.com/2")
        compose.onAllNodesWithText("Only YouTube and Facebook for now", substring = true).assertCountEquals(0)
    }

    @Test
    fun `TC-SAVE-7 an empty field`() {
        addLink()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertThat(asked).isEmpty() }
        compose.onNodeWithText(context.getString(app.cliptiffin.R.string.add_empty)).assertIsDisplayed()
    }

    private val context: Context get() = compose.activity
}
