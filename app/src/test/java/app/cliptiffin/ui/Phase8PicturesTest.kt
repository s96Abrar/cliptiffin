package app.cliptiffin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import app.cliptiffin.Look
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.FoundIn
import app.cliptiffin.data.SearchHit
import app.cliptiffin.data.TranscriptView
import app.cliptiffin.matchesLooks
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.search.SearchScreen
import app.cliptiffin.ui.search.SearchUiState
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.transcript.AddTextBody
import app.cliptiffin.ui.transcript.AddTextProblem
import app.cliptiffin.ui.transcript.AddTextUiState
import app.cliptiffin.ui.transcript.Bar
import app.cliptiffin.ui.transcript.KeyCheck
import app.cliptiffin.ui.transcript.ServiceUiState
import app.cliptiffin.ui.transcript.TextHelpActions
import app.cliptiffin.ui.transcript.TextHelpBody
import app.cliptiffin.ui.transcript.TranscriptActions
import app.cliptiffin.ui.transcript.TranscriptLines
import app.cliptiffin.ui.transcript.TranscriptScreen
import app.cliptiffin.ui.transcript.TranscriptUiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The screens of phase 8: S-12, S-04 and S-08. */
@RunWith(RobolectricTestRunner::class)
class Phase8PicturesTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val light = listOf(Look.LIGHT, Look.DARK)
    private val ending = "7Q2x"

    // --- S-12, the text help and Add text ---

    private fun help(name: String, state: ServiceUiState, looks: List<Look> = light, fromSettings: Boolean = false) =
        compose.matchesLooks(name, looks, sheet = true) { TextHelpBody(state, fromSettings, TextHelpActions(onPasteText = {})) }

    private fun key(check: KeyCheck, opened: Boolean = true, clipboard: Boolean = false, ending: String = "") =
        ServiceUiState.EnterKey(opened = opened, clipboardHasText = clipboard, check = check, ending = ending)

    @Test
    fun `TC-UI-1 S-12 step A`() = help("help-a", ServiceUiState.Explain, Look.everywhere)

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun `TC-UI-1 S-12 step A on a small landscape screen reaches Not now`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { TextHelpBody(ServiceUiState.Explain, false, TextHelpActions(onPasteText = {})) }
        }
        // The button sits below the scrolling part of the sheet, so it is always shown: it is only checked to be on screen.
        compose.onNode(hasText("Not now") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land", fontScale = 2f)
    fun `TC-UI-1 S-12 step A on a small landscape screen with large text scrolls to Not now`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { TextHelpBody(ServiceUiState.Explain, false, TextHelpActions(onPasteText = {})) }
        }
        compose.onNode(hasText("Not now") and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 S-12 step A on its side`() = help("help-a-landscape", ServiceUiState.Explain, listOf(Look.LARGE_TEXT))

    @Test
    fun `TC-UI-1 S-12 step B at the start`() = help("help-b-start", key(KeyCheck.EMPTY, opened = false), Look.everywhere)

    @Test
    fun `TC-UI-1 S-12 step B back from Groq`() = help("help-b-back", key(KeyCheck.EMPTY, opened = true, clipboard = true))

    @Test
    fun `TC-UI-1 S-12 step B while checking`() = help("help-b-checking", key(KeyCheck.CHECKING, ending = ending))

    @Test
    fun `TC-UI-1 S-12 step B works`() = help("help-b-works", key(KeyCheck.WORKS, ending = ending), Look.everywhere)

    @Test
    fun `TC-UI-1 S-12 step B wrong format`() = help("help-b-format", key(KeyCheck.WRONG_FORMAT))

    @Test
    fun `TC-UI-1 S-12 step B refused`() = help("help-b-rejected", key(KeyCheck.REJECTED, ending = ending))

    @Test
    fun `TC-UI-1 S-12 step B not reached`() = help("help-b-offline", key(KeyCheck.NOT_REACHED, ending = ending))

    private fun addText(name: String, state: AddTextUiState, looks: List<Look>, text: String = "") {
        val field = TextFieldState(text)
        compose.matchesLooks(name, looks, sheet = true) {
            AddTextBody(field, state, onPaste = {}, onPick = {}, onSave = {}, onEdited = {}, onReplace = {})
        }
    }

    @Test
    fun `TC-UI-1 add text`() = addText("add-text", AddTextUiState(), Look.everywhere, text = "00:01\nআগে চাল ধুয়ে নিন")

    @Test
    fun `TC-UI-1 add text with an error`() = addText("add-text-error", AddTextUiState(problem = AddTextProblem.BAD_FILE), listOf(Look.LIGHT))

    // --- S-04, the reader ---

    private val lines = listOf(
        Segment(0, 3_500, "Welcome back to the workshop, today we start with the base"),
        Segment(4_000, 8_000, "আগে চাল ধুয়ে নিন, তারপর ক্ষীর বসান"),
        Segment(8_500, 12_000, "Soak it for half an hour before you light the stove"),
        Segment(12_500, 16_000, "هذا كِتَابٌ جديد والكتاب عن الكتب"),
        Segment(16_500, 20_000, "Then add the sugar slowly and keep stirring"),
        Segment(20_500, 24_000, "The kheer is ready when the rice is soft"),
        Segment(24_500, 28_000, "Serve it warm or let it cool in the bowl"),
        Segment(28_500, 31_000, "Thanks for watching, see you next time"),
    )

    private fun reader(query: String = "", matches: List<Int> = emptyList(), row: ClipRow = Samples.ridge) = TranscriptUiState.Ready(
        row, TranscriptView("en", TranscriptSource.CAPTIONS, lines), hasTimes = true, showTimes = true, query = query, matches = matches,
        currentMatch = if (matches.isEmpty()) -1 else 0,
        // As the ViewModel has it: only a line of a YouTube clip opens something, and only that time stands in a pill.
        linesOpen = row.platform == Platform.YOUTUBE, startLine = 0,
    )

    private val actions = TranscriptActions()

    @Test
    fun `TC-UI-1 reader`() = compose.matchesLooks("reader", Look.everywhere) {
        Box(Modifier.fillMaxSize()) { TranscriptScreen(reader(), actions) }
    }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 reader on its side`() = compose.matchesLooks("reader-landscape", listOf(Look.LARGE_TEXT)) {
        Box(Modifier.fillMaxSize()) { TranscriptScreen(reader(), actions) }
    }

    @Test
    fun `TC-UI-1 reader of a Facebook clip`() = compose.matchesLooks("reader-facebook", listOf(Look.LIGHT)) {
        Box(Modifier.fillMaxSize()) { TranscriptScreen(reader(row = Samples.ridge.copy(platform = Platform.FACEBOOK)), actions) }
    }

    @Test
    fun `TC-UI-1 reader while finding`() = compose.matchesLooks("reader-find", listOf(Look.LIGHT, Look.DARK, Look.LARGE_TEXT)) {
        // The bar of the find, over the lines: the screen itself opens a find only with a tap.
        val state = reader("soak", listOf(2, 5))
        Column(Modifier.fillMaxSize()) {
            Bar(state, finding = true, query = "soak", actions = actions, onOpenFind = {}, onQuery = {}, onClose = {})
            TranscriptLines(state, {}, Modifier.fillMaxSize(), header = {})
        }
    }

    @Test
    fun `TC-UI-1 reader without its text`() = compose.matchesLooks("reader-gone", listOf(Look.LIGHT)) {
        Box(Modifier.fillMaxSize()) { TranscriptScreen(TranscriptUiState.Missing, actions) }
    }

    // --- S-08, search ---

    private val hits = listOf(
        SearchHit(Samples.wheel, FoundIn.TEXT, 1, listOf(Segment(9_000, 11_000, "ক্ষীর বসান"), Segment(14_000, 16_000, "আগে চাল ধুয়ে নিন, তারপর ক্ষীর বসান"), Segment(18_000, 20_000, "after"))),
        SearchHit(Samples.ridge, FoundIn.TITLE, null, emptyList()),
        SearchHit(Samples.redis, FoundIn.AUTHOR, null, emptyList()),
    )

    private fun search(name: String, state: SearchUiState, looks: List<Look>) = compose.matchesLooks(name, looks) {
        Box(Modifier.fillMaxSize()) { SearchScreen(state, onType = {}, onOpen = {}, onClearRecent = {}, onBack = {}) }
    }

    @Test
    fun `TC-UI-1 search with hits in a text, a title and an author`() =
        search("search", SearchUiState(query = "চা", hits = hits, hitsFor = "চা"), Look.everywhere)

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 search on its side`() = search("search-landscape", SearchUiState(query = "চা", hits = hits, hitsFor = "চা"), listOf(Look.LARGE_TEXT))

    @Test
    fun `TC-UI-1 search with recent searches`() =
        search("search-recent", SearchUiState(query = "", recent = listOf("চা", "walk", "ridge")), light)

    @Test
    fun `TC-UI-1 search that finds nothing`() =
        search("search-none", SearchUiState(query = "zebra", hits = emptyList(), hitsFor = "zebra"), listOf(Look.LIGHT))
}
