package app.cliptiffin.ui.search

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.data.FoundIn
import app.cliptiffin.data.SearchHit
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
class SearchScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private var state by mutableStateOf(SearchUiState(query = ""))
    private var shown = false
    private val typed = mutableListOf<String>()
    private val opened = mutableListOf<SearchHit>()
    private var cleared = 0

    private val restoration by lazy { StateRestorationTester(compose) }

    private fun screen(new: SearchUiState) {
        state = new
        if (!shown) {
            shown = true
            restoration.setContent {
                ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                    SearchScreen(state, onType = { typed += it }, onOpen = { opened += it }, onClearRecent = { cleared++ }, onBack = {})
                }
            }
        }
    }

    private val titleHit = SearchHit(Samples.ridge, FoundIn.TITLE, null, emptyList())
    private val authorHit = SearchHit(Samples.redis, FoundIn.AUTHOR, null, emptyList())
    private val textLines = listOf(Segment(12_000, 13_500, "the lines before"), Segment(14_000, 16_000, "a walk along the ridge"), Segment(16_500, 18_000, "after"))
    private val textHit = SearchHit(Samples.wheel, FoundIn.TEXT, 1, textLines)
    private val untimedHit = SearchHit(Samples.train, FoundIn.TEXT, 0, listOf(Segment(-1, -1, "a walk without a time")))

    @Test
    fun `TC-SRCH-1 one hit of each kind says where it was found`() {
        screen(SearchUiState(query = "walk", hits = listOf(titleHit, authorHit, textHit), hitsFor = "walk"))
        compose.onNodeWithText(text(R.string.search_in_title)).assertExists()
        compose.onNodeWithText(text(R.string.search_in_author)).assertExists()
        compose.onNodeWithText(text(R.string.search_in_text, "0:14")).assertExists()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.search_count, 3, 3)).assertExists()
        compose.onNodeWithText(text(R.string.search_in_text, "0:14")).performClick()
        assertThat(opened).containsExactly(textHit)
    }

    @Test
    fun `TC-SRCH-1 a text without times says so`() {
        screen(SearchUiState(query = "walk", hits = listOf(untimedHit), hitsFor = "walk"))
        compose.onNodeWithText(text(R.string.search_in_text_no_time)).assertExists()
    }

    @Test
    fun `TC-SRCH-1 nothing found names the words that were searched for`() {
        screen(SearchUiState(query = "zebra", hits = emptyList(), hitsFor = "zebra"))
        compose.onNodeWithText(text(R.string.search_none_title, "zebra")).assertExists()
        compose.onNodeWithText(text(R.string.search_none_body)).assertExists()
    }

    @Test
    fun `TC-SRCH-1 a tap on a recent search sets it`() {
        screen(SearchUiState(query = "", recent = listOf("walk", "train")))
        compose.onNodeWithText(text(R.string.search_recent)).assertExists()
        compose.onNodeWithText("train").performClick()
        assertThat(typed).containsExactly("train")
        compose.onNode(hasSetTextAction()).assert(hasEditableText("train"))
    }

    @Test
    fun `TC-SRCH-1 nothing typed and nothing recent shows the prompt`() {
        screen(SearchUiState(query = ""))
        compose.onNodeWithText(text(R.string.search_prompt)).assertExists()
    }

    private fun hasEditableText(words: String) = SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(words))

    @Test
    fun `S-08 the cursor stands behind the words, also after the phone was turned`() {
        screen(SearchUiState(query = "rid"))
        compose.onNode(hasSetTextAction()).performTextInput("g")
        compose.onNode(hasSetTextAction()).assert(hasEditableText("ridg"))
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).performTextInput("e")
        compose.onNode(hasSetTextAction()).assert(hasEditableText("ridge"))
        assertThat(typed).containsExactly("ridg", "ridge").inOrder()
    }

    @Test
    fun `S-08 the empty field has a name for TalkBack`() {
        screen(SearchUiState(query = ""))
        compose.onNode(hasSetTextAction()).assert(hasText(text(R.string.lib_search_hint))).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `S-08 recent searches, the count and nothing found begin on one edge`() {
        fun left(words: String) = compose.onNodeWithText(words, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        screen(SearchUiState(query = "", recent = listOf("walk")))
        val recent = left(text(R.string.search_recent))
        screen(SearchUiState(query = "walk", hits = listOf(titleHit), hitsFor = "walk"))
        val count = left(context.resources.getQuantityString(R.plurals.search_count, 1, 1))
        screen(SearchUiState(query = "zebra", hits = emptyList(), hitsFor = "zebra"))
        val none = left(text(R.string.search_none_title, "zebra"))
        assertThat(listOf(recent, none)).containsExactly(count, count)
    }
}
