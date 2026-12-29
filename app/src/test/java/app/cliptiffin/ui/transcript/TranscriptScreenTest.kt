package app.cliptiffin.ui.transcript

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.TranscriptView
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranscriptScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private var state by mutableStateOf<TranscriptUiState>(TranscriptUiState.Loading)
    private var shown = false
    private val calls = mutableListOf<String>()
    private val finds = mutableListOf<String>()
    private val actions = TranscriptActions(
        onBack = { calls += "back" }, onFind = { finds += it }, onMove = { calls += "move $it" }, onTimes = { calls += "times" },
        onSave = { calls += "save ${if (it) "srt" else "txt"}" }, onReplace = { calls += "replace" }, onRemove = { calls += "remove" },
        onCopy = { calls += "copy" }, onShare = { calls += "share" }, onGetText = { calls += "get" },
    )

    private val restoration by lazy { StateRestorationTester(compose) }

    private fun screen(new: TranscriptUiState) {
        state = new
        if (!shown) {
            shown = true
            restoration.setContent {
                ClipTiffinTheme(darkTheme = false, reducedMotion = true) { TranscriptScreen(state, actions) }
            }
        }
    }

    private val lines = List(8) { Segment(it * 4_000L, it * 4_000L + 3_500, "line ${it + 1} of the text") }

    private fun ready(
        transcript: TranscriptView = TranscriptView("en", TranscriptSource.CAPTIONS, lines),
        hasTimes: Boolean = true, query: String = "", matches: List<Int> = emptyList(), currentMatch: Int = -1,
    ) = TranscriptUiState.Ready(
        Samples.ridge, transcript, hasTimes, showTimes = true, query = query, matches = matches, currentMatch = currentMatch,
        linesOpen = false, startLine = 0,
    )

    private fun openMenu() {
        compose.onNodeWithContentDescription(text(R.string.a11y_menu)).performClick()
    }

    @Test
    fun `TC-RDR-1 the menu with times has five entries`() {
        screen(ready())
        openMenu()
        compose.onNodeWithText(text(R.string.text_hide_times)).assertExists()
        compose.onNodeWithText(text(R.string.text_save_txt)).assertExists()
        compose.onNodeWithText(text(R.string.text_save_srt)).assertExists()
        compose.onNodeWithText(text(R.string.clip_replace_text)).assertExists()
        compose.onNodeWithText(text(R.string.clip_remove_text)).assertExists()
    }

    @Test
    fun `TC-RDR-1 the menu without times has no times and no srt`() {
        screen(ready(hasTimes = false))
        openMenu()
        compose.onNodeWithText(text(R.string.text_save_txt)).assertExists()
        compose.onNodeWithText(text(R.string.clip_replace_text)).assertExists()
        compose.onNodeWithText(text(R.string.clip_remove_text)).assertExists()
        compose.onNodeWithText(text(R.string.text_save_srt)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.text_hide_times)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.text_show_times)).assertDoesNotExist()
    }

    @Test
    fun `TC-RDR-1 find counts from one and goes back to the bar`() {
        screen(ready(query = "line", matches = List(7) { it }, currentMatch = 1))
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("line")
        assertThat(finds.last()).isEqualTo("line")
        compose.onNodeWithText(text(R.string.text_find_count, 2, 7)).assertExists()
        compose.onNodeWithContentDescription(text(R.string.a11y_back)).performClick()
        assertThat(finds.last()).isEqualTo("")
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).assertExists()
    }

    @Test
    fun `TC-RDR-1 a find with no match says so under the bar`() {
        screen(ready(query = "zebra", matches = emptyList(), currentMatch = -1))
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).performClick()
        compose.onNodeWithText(text(R.string.text_find_none, "zebra")).assertExists()
    }

    @Test
    fun `TC-RDR-1 remove asks, and only the red button removes`() {
        screen(ready())
        openMenu()
        compose.onNodeWithText(text(R.string.clip_remove_text)).performClick()
        compose.onNodeWithText(text(R.string.dlg_remove_text_title)).assertExists()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertThat(calls).doesNotContain("remove")
        openMenu()
        compose.onNodeWithText(text(R.string.clip_remove_text)).performClick()
        compose.onNodeWithText(text(R.string.dlg_remove_text_button)).performClick()
        assertThat(calls.count { it == "remove" }).isEqualTo(1)
    }

    @Test
    fun `TC-RDR-1 a text that is gone offers Get text`() {
        screen(TranscriptUiState.Missing)
        compose.onNodeWithText(text(R.string.text_gone)).assertExists()
        compose.onNodeWithText(text(R.string.text_gone_button)).performClick()
        assertThat(calls).containsExactly("get")
    }

    @Test
    fun `TC-RDR-1 the source line names each source, and a language that is not known`() {
        val english = "English"
        val cases = listOf(
            TranscriptView("en", TranscriptSource.CAPTIONS, lines) to text(R.string.text_source_captions, english),
            TranscriptView("en", TranscriptSource.AUTO_CAPTIONS, lines) to text(R.string.text_source_auto, english),
            TranscriptView("en", TranscriptSource.SERVICE, lines) to text(R.string.text_source_groq, english),
            TranscriptView("en", TranscriptSource.IMPORTED, lines) to text(R.string.text_source_added),
            TranscriptView(null, TranscriptSource.CAPTIONS, lines) to text(R.string.text_source_captions, text(R.string.text_language_unknown)),
        )
        for ((transcript, line) in cases) {
            screen(ready(transcript))
            compose.onNodeWithText(line).assertExists()
        }
    }

    @Test
    fun `S-04 after a turn the cursor is behind the words, and a new page hears them`() {
        screen(ready())
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("lin")
        finds.clear()
        // The state still has no query, as after Android closed the app: the model is new.
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertThat(finds).containsExactly("lin")
        compose.onNode(hasSetTextAction()).performTextInput("e")
        assertThat(finds).containsExactly("lin", "line").inOrder()
    }

    @Test
    fun `S-04 the text goes while finding, and back still leaves`() {
        screen(ready())
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).performClick()
        screen(TranscriptUiState.Missing)
        compose.onNodeWithContentDescription(text(R.string.a11y_back)).performClick()
        assertThat(calls).containsExactly("back")
    }

    @Test
    fun `S-04 the picture tells TalkBack what a tap does`() {
        screen(ready())
        compose.onNodeWithContentDescription(context.getString(R.string.action_watch_in, "YouTube")).assertHasClickAction()
    }

    @Test
    fun `S-04 the words line up, also past the first hour`() {
        val long = listOf(Segment(4_000, 5_000, "near the start"), Segment(36_123_000, 36_124_000, "ten hours in"))
        screen(ready(TranscriptView("en", TranscriptSource.CAPTIONS, long)))
        val lefts = long.map { compose.onNodeWithText(it.text, useUnmergedTree = true).getUnclippedBoundsInRoot().left }
        assertThat(lefts[0]).isEqualTo(lefts[1])
    }

    @Test
    fun `S-04 the find field is big enough to touch`() {
        screen(ready())
        compose.onNodeWithContentDescription(text(R.string.a11y_find)).performClick()
        compose.onNode(hasSetTextAction()).assertHeightIsAtLeast(48.dp)
    }
}
