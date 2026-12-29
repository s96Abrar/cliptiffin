package app.cliptiffin.ui.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val asked = mutableListOf<String>()
    private val actions = LibraryActions(
        onTab = { asked += "tab $it" }, onFilter = { asked += "filter ${it.amount}" }, onClearFilters = { asked += "clear" }, onAdd = { asked += "add" },
        onWatch = { asked += "watch ${it.id}" }, onOpen = { asked += "open ${it.id}" }, onSelect = { asked += "select $it" }, onSelectAll = { asked += "all" },
        onStopSelecting = { asked += "stop" }, onStatus = { id, to -> asked += "$to $id" }, onDelete = { asked += "delete $it" }, onFinished = { id, yes -> asked += "finished $id $yes" },
        onShare = { asked += "share $it" }, onOffer = { asked += "offer $it" },
    )
    private val plain = Samples.slots()
    private val rows = listOf(Samples.biryani, Samples.ridge, Samples.khichuri).map { it.copy(slots = plain) }
    private var state by mutableStateOf<LibraryUiState>(ready())

    private fun ready(
        rows: List<ClipRow> = this.rows, filter: LibraryFilter = LibraryFilter(), empty: LibraryEmpty? = null, continueRow: List<ClipRow> = emptyList(),
        card: ClipRow? = null, selected: Set<Long> = emptySet(), offer: Boolean = false,
    ) = LibraryUiState.Ready(filter, mapOf(LibraryTab.NOT_WATCHED to 3), continueRow, rows, empty, card, selected, false, offer)

    private fun show(tester: StateRestorationTester? = null) {
        val content = @androidx.compose.runtime.Composable {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { LibraryScreen(state, 0, false, actions, PaddingValues()) }
        }
        if (tester == null) compose.setContent { content() } else tester.setContent { content() }
    }

    private fun row(title: String): SemanticsNodeInteraction = compose.onNode(hasContentDescription(title, substring = true) and hasClickAction())

    private fun actionsOf(title: String) = row(title).fetchSemanticsNode().config[SemanticsActions.CustomActions]

    @Test
    fun `TC-LIB-3 each emptiness has its own words`() {
        show()
        val words = mapOf(
            LibraryEmpty.FIRST_USE to "Nothing saved yet", LibraryEmpty.ALL_WATCHED to "All caught up", LibraryEmpty.NO_MATCH to "No clips match",
            LibraryEmpty.NO_WATCHING to compose.activity.getString(app.cliptiffin.R.string.lib_empty_watching),
            LibraryEmpty.NO_WATCHED to compose.activity.getString(app.cliptiffin.R.string.lib_empty_watched),
        )
        assertThat(words.values.toSet()).hasSize(5)
        words.forEach { (kind, text) ->
            compose.runOnIdle { state = ready(emptyList(), empty = kind) }
            compose.onNodeWithText(text).assertIsDisplayed()
        }
        compose.runOnIdle { state = ready(emptyList(), empty = LibraryEmpty.ALL_WATCHED) }
        compose.onNodeWithText("See watched").performClick()
        compose.runOnIdle { state = ready(emptyList(), empty = LibraryEmpty.NO_MATCH) }
        compose.onNodeWithText("Clear filters").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("tab WATCHED", "clear").inOrder() }
    }

    @Test
    fun `TC-LIB-4 the place in the list survives process death`() {
        state = ready((1..60L).map { Samples.ridge.copy(id = it, title = "Clip number $it", slots = plain) })
        val tester = StateRestorationTester(compose)
        show(tester)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(40)
        compose.onAllNodesWithText("Clip number 1").assertCountEquals(0)
        tester.emulateSavedInstanceStateRestore()
        row("Clip number 41").assertIsDisplayed()
    }

    @Test
    fun `TC-LIB-4 another filter starts at its top`() {
        val many = (1..60L).map { Samples.ridge.copy(id = it, title = "Clip number $it.", slots = plain) }
        state = ready(many)
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(40)
        compose.runOnIdle { state = ready(many, LibraryFilter(LibraryTab.ALL)) }
        row("Clip number 1.").assertIsDisplayed()
    }

    @Test
    fun `TC-LIB-5 the picture watches, the text opens, holding selects`() {
        show()
        compose.onNodeWithText("One-pot chicken biryani, no oven", useUnmergedTree = true).performClick()
        row("One-pot chicken").performTouchInput { click(androidx.compose.ui.geometry.Offset(40.dp.toPx(), 40.dp.toPx())) }
        row("Three days").performTouchInput { longClick(center) }
        compose.runOnIdle { assertThat(asked).containsExactly("open 1", "watch 1", "select 2").inOrder() }
    }

    @Test
    fun `TC-SEL-2 while selecting a tap selects, and back stops`() {
        state = ready(selected = setOf(1L), card = rows[1], continueRow = listOf(Samples.redis))
        show()
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        compose.onAllNodesWithText("Continue").assertCountEquals(0)
        compose.onAllNodesWithText("Finished watching?").assertCountEquals(0)
        row("Three days").performTouchInput { click(androidx.compose.ui.geometry.Offset(40.dp.toPx(), 40.dp.toPx())) }
        compose.onNodeWithText("Select all").performClick()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertThat(asked).containsExactly("select 2", "all", "stop").inOrder() }
    }

    @Test
    fun `swiping marks watched or deletes, and the row can come back`() {
        show()
        row("Three days").performTouchInput { swipeRight(0f, width.toFloat()) }
        compose.waitForIdle()
        row("Three days").performTouchInput { swipeLeft(width.toFloat(), 0f) }
        compose.runOnIdle { assertThat(asked).containsExactly("WATCHED 2", "delete 2").inOrder() }
        row("Three days").assertIsDisplayed()
    }

    @Test
    fun `a watched clip can't be swiped to watched`() {
        state = ready(listOf(rows[1].copy(watchState = WatchState.WATCHED)))
        show()
        row("Three days").performTouchInput { swipeRight(0f, width.toFloat()) }
        compose.runOnIdle { assertThat(asked).isEmpty() }
    }

    @Test
    fun `TC-A11Y-6 everything a finger can do is an action`() {
        state = ready(listOf(rows[0], rows[1].copy(watchState = WatchState.WATCHED)))
        show()
        assertThat(actionsOf("One-pot").map { it.label }).containsExactly("Watch in Facebook", "Share", "Mark as watched", "Select", "Delete clip").inOrder()
        assertThat(actionsOf("Three days").map { it.label }).containsExactly("Watch in YouTube", "Share", "Mark as not watched", "Select", "Delete clip").inOrder()
        compose.runOnIdle { actionsOf("One-pot").forEach { it.action() } }
        assertThat(asked).containsExactly("watch 1", "share 1", "WATCHED 1", "select 1", "delete 1").inOrder()
    }

    @Test
    fun `a row without a file offers Watch in the site, then Share`() {
        state = ready(listOf(rows[1]))
        show()
        assertThat(actionsOf("Three days").map { it.label }).containsExactly("Watch in YouTube", "Share", "Mark as watched", "Select", "Delete clip").inOrder()
    }

    @Test
    fun `a row with a stored video offers Play, then Share`() {
        state = ready(listOf(Samples.biryani))
        show()
        assertThat(actionsOf("One-pot").map { it.label }).containsExactly("Play", "Share", "Mark as watched", "Select", "Delete clip").inOrder()
    }

    @Test
    fun `TC-WCH-6 the Continue card of a stored clip says it was opened and plays`() {
        state = ready(continueRow = listOf(Samples.redis))
        show()
        compose.onNodeWithText("Opened in another app").assertIsDisplayed()
        compose.onNodeWithContentDescription("Play. Redis", substring = true).performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("watch 4") }
    }

    @Test
    fun `TC-A11Y-6 pills and the filter button say their numbers`() {
        state = ready(filter = LibraryFilter(platform = Platform.YOUTUBE, stored = setOf(JobType.VIDEO)))
        show()
        compose.onNodeWithContentDescription("Not watched, 3 clips").assertExists()
        compose.onNodeWithContentDescription("Show and sort, 2 filters on").assertExists()
        compose.onNodeWithContentDescription("Remove filter: YouTube").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("filter 1") }
    }

    @Test
    fun `TC-A11Y-2 everything is large enough to touch`() {
        state = ready(card = Samples.train, continueRow = listOf(Samples.redis), filter = LibraryFilter(platform = Platform.YOUTUBE))
        show()
        compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
            val found = compose.onNode(androidx.compose.ui.test.SemanticsMatcher("node ${node.id}") { it.id == node.id })
            found.assertHeightIsAtLeast(48.dp)
            found.assertWidthIsAtLeast(48.dp)
        }
    }

    @Test
    fun `the finished card answers for its clip`() {
        state = ready(card = Samples.train)
        show()
        compose.onNodeWithText("Not yet").performClick()
        compose.onNode(hasText("Watched") and hasClickAction() and !hasContentDescription("Watched", substring = true)).performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("finished 7 false", "finished 7 true").inOrder() }
    }

    // --- The offer of the clean-up (phase 9, step B) ---

    @Test
    fun `the offer answers Turn on and No thanks`() {
        state = ready(offer = true)
        show()
        compose.onNodeWithText("Tidy up after watching?").assertIsDisplayed()
        compose.onNodeWithText("Turn on").performClick()
        compose.onNodeWithText("No thanks").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("offer true", "offer false").inOrder() }
    }

    @Test
    fun `the offer is not there while clips are selected`() {
        state = ready(offer = true, selected = setOf(rows[0].id))
        show()
        compose.onNodeWithText("Tidy up after watching?").assertDoesNotExist()
    }
}
