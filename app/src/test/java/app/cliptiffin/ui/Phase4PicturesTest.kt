package app.cliptiffin.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection
import app.cliptiffin.Look
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.clip.ClipActions
import app.cliptiffin.ui.clip.ClipScreen
import app.cliptiffin.ui.clip.ClipUiState
import app.cliptiffin.ui.clip.DeleteDialog
import app.cliptiffin.ui.clip.RenameBody
import app.cliptiffin.ui.firstrun.FirstRunScreen
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.library.LibraryActions
import app.cliptiffin.ui.library.LibraryEmpty
import app.cliptiffin.ui.library.LibraryScreen
import app.cliptiffin.ui.library.LibraryUiState
import app.cliptiffin.ui.library.SelectionActions
import app.cliptiffin.ui.library.SelectionBar
import app.cliptiffin.ui.library.ShowAndSortBody
import app.cliptiffin.ui.nav.AppNav
import app.cliptiffin.ui.nav.Tab
import app.cliptiffin.ui.nav.rememberAppNavState
import app.cliptiffin.ui.save.AddLinkBody
import app.cliptiffin.ui.save.SaveActions
import app.cliptiffin.ui.save.SaveOverlay
import app.cliptiffin.ui.save.SaveUiState
import app.cliptiffin.ui.settings.LibraryFileUiState
import app.cliptiffin.ui.settings.SettingsActions
import app.cliptiffin.ui.settings.SettingsScreen
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every state of the phase 4 screens as a picture (TC-UI-1). Look at each one next to docs/design/mockups.png. */
@RunWith(RobolectricTestRunner::class)
class Phase4PicturesTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val lightAndDark = listOf(Look.LIGHT, Look.DARK)
    private val hour = 3_600_000L

    /** Tuesday 6 January 2026, 14:00 UTC, which is where the test JVM's clock texts are counted from. */
    private val now = 1_767_708_000_000L
    private val counts = mapOf(LibraryTab.NOT_WATCHED to 12, LibraryTab.WATCHING to 3, LibraryTab.WATCHED to 40, LibraryTab.ALL to 55)

    private fun ClipRow.saved(ago: Long) = copy(savedAt = now - ago)
    private val rows = listOf(
        Samples.biryani.copy(slots = Samples.slots()).saved(2 * 60_000), Samples.ridge.copy(slots = Samples.slots()).saved(3 * hour),
        Samples.khichuri.saved(26 * hour), Samples.basil.saved(50 * hour), Samples.wheel.copy(watchState = WatchState.NOT_WATCHED, positionMs = 0, slots = Samples.slots()).saved(100 * hour),
    )
    private val watching = listOf(Samples.redis, Samples.bike, Samples.train).map { it.copy(slots = Samples.slots()).saved(30 * hour) }

    private fun ready(
        filter: LibraryFilter = LibraryFilter(), rows: List<ClipRow> = this.rows, continueRow: List<ClipRow> = watching, empty: LibraryEmpty? = null,
        card: ClipRow? = null, selected: Set<Long> = emptySet(),
    ) = LibraryUiState.Ready(filter, if (empty == LibraryEmpty.FIRST_USE) emptyMap() else counts, continueRow, rows, empty, card, selected, refreshing = false)

    private fun library(name: String, state: LibraryUiState, looks: List<Look> = lightAndDark, offline: Boolean = false) = compose.matchesLooks(name, looks) {
        val selected = (state as? LibraryUiState.Ready)?.selected.orEmpty()
        AppNav(
            rememberAppNavState(),
            { _, padding -> LibraryScreen(state, now, offline, LibraryActions(onOpenYouTube = {}), padding) },
            {},
            barInstead = if (selected.isEmpty()) null else { { SelectionBar(selected.size == 1, SelectionActions({}, {}, {}, {}, {})) } },
        ) {}
    }

    @Test
    fun `TC-UI-1 library`() = library("library", ready(), Look.entries)

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 library on its side`() = library("library-landscape", ready(), lightAndDark + Look.LARGE_TEXT)

    @Test
    fun `TC-UI-1 library with the finished card`() =
        library("library-finished", ready(LibraryFilter(LibraryTab.WATCHING), watching, emptyList(), card = watching.last()))

    @Test
    fun `TC-UI-1 library with filters`() = library(
        "library-filtered",
        ready(LibraryFilter(LibraryTab.ALL, Platform.YOUTUBE, setOf(JobType.VIDEO), underThreeMinutes = true), rows.take(2), emptyList()), Look.everywhere,
    )

    @Test
    fun `TC-UI-1 library while selecting`() = library("library-selected", ready(continueRow = emptyList(), selected = setOf(rows[0].id, rows[2].id)), Look.everywhere)

    @Test
    fun `TC-UI-1 library without details`() = library(
        "library-pending",
        ready(rows = listOf(rows[1].copy(title = null, author = null, thumbPath = null, durationMs = null, metaState = MetaState.PENDING), rows[0].copy(title = null, author = null, thumbPath = null, durationMs = null, metaState = MetaState.PENDING), rows[2]), continueRow = emptyList()),
        offline = true,
    )

    @Test
    fun `TC-UI-1 empty library`() = library("library-first", ready(rows = emptyList(), continueRow = emptyList(), empty = LibraryEmpty.FIRST_USE), Look.everywhere)

    @Test
    fun `TC-UI-1 all watched`() = library("library-all-watched", ready(rows = emptyList(), continueRow = emptyList(), empty = LibraryEmpty.ALL_WATCHED))

    @Test
    fun `TC-UI-1 nothing fits the filter`() =
        library("library-no-match", ready(LibraryFilter(platform = Platform.FACEBOOK), emptyList(), emptyList(), LibraryEmpty.NO_MATCH), listOf(Look.LIGHT))

    @Test
    fun `TC-UI-1 settings`() = compose.matchesLooks("settings-tab", Look.everywhere) {
        val state = rememberAppNavState()
        if (state.tab != Tab.SETTINGS) state.openTab(Tab.SETTINGS)
        AppNav(state, { _, padding -> SettingsScreen(padding, "0.4.0 (42)", Samples.settings, LibraryFileUiState(), listOf("en", "bn"), SettingsActions()) }, {}) {}
    }

    // --- Clip ---

    private fun view(row: ClipRow, error: ErrorCode? = null) = ClipView(row, "https://example.com/", "https://example.com/", error, emptyMap(), null, null, false)

    private fun clip(name: String, row: ClipRow, looks: List<Look> = lightAndDark, error: ErrorCode? = null, ask: Boolean = false) = compose.matchesLooks(name, looks) {
        Box(Modifier.fillMaxSize()) {
            ClipScreen(ClipUiState.Ready(view(row, error), ask, false, false, false, false), null, now, ClipActions())
        }
    }

    @Test
    fun `TC-UI-1 clip`() = clip("clip", watching[0], Look.entries)

    @Test
    fun `TC-UI-1 tall clip`() = clip("clip-tall", rows[0], Look.everywhere)

    @Test
    fun `TC-UI-1 clip without a picture`() = clip(
        "clip-problem", rows[2].copy(title = null, author = null, thumbPath = null, durationMs = null, metaState = MetaState.FAILED), Look.everywhere, ErrorCode.LOGIN_REQUIRED,
    )

    @Test
    fun `TC-UI-1 clip with the finished card`() = clip("clip-finished", watching[1], ask = true)

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 clip on its side`() = clip("clip-landscape", watching[0], lightAndDark + Look.LARGE_TEXT)

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 tall clip on its side`() = clip("clip-tall-landscape", rows[0])

    // --- First run and sheets ---

    @Test
    fun `TC-UI-1 first run`() = compose.matchesLooks("first-run", Look.entries) { FirstRunScreen(listOf(Platform.YOUTUBE, Platform.FACEBOOK), {}, {}, {}) }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 first run on its side`() = compose.matchesLooks("first-run-landscape", listOf(Look.LARGE_TEXT)) {
        FirstRunScreen(listOf(Platform.YOUTUBE, Platform.FACEBOOK), {}, {}, {})
    }

    @Test
    fun `TC-UI-1 show and sort`() = compose.matchesLooks("filter-sheet", Look.everywhere, sheet = true) {
        ShowAndSortBody(LibraryFilter(platform = Platform.YOUTUBE, stored = setOf(JobType.VIDEO)), {}, 7, {})
    }

    @Test
    fun `TC-UI-1 rename`() = compose.matchesLooks("rename-sheet", Look.everywhere, sheet = true) { RenameBody(rows[0].title!!) {} }

    @Test
    fun `TC-UI-1 add a link`() = compose.matchesLooks("add-link", Look.everywhere, sheet = true) {
        AddLinkBody(SaveUiState.Saving, {}, {}, SaveActions({}, {}, {}, {}))
    }

    private val done = SaveUiState.Done(rows[1], alreadySaved = false, firstEver = false, offline = false)

    @Test
    fun `TC-UI-1 save sheet`() = overlay("save-done") { SaveOverlay(done, SaveActions({}, {}, {}, {})) }

    @Test
    fun `TC-UI-1 save sheet at night`() = overlay("save-done-dark", dark = true) { SaveOverlay(done, SaveActions({}, {}, {}, {})) }

    @Test
    fun `TC-UI-1 save sheet at large text`() = overlay("save-done-large_text", fontScale = Look.LARGE_TEXT.fontScale) { SaveOverlay(done, SaveActions({}, {}, {}, {})) }

    @Test
    fun `TC-UI-1 save sheet right to left`() = overlay("save-done-rtl", rtl = true) { SaveOverlay(done, SaveActions({}, {}, {}, {})) }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 save sheet on its side at large text`() = overlay("save-landscape-large_text", fontScale = Look.LARGE_TEXT.fontScale) {
        SaveOverlay(done, SaveActions({}, {}, {}, {}))
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun `TC-UI-1 save sheet on a small landscape screen reaches Rename`() {
        compose.setContent { ClipTiffinTheme(darkTheme = false, reducedMotion = true) { SaveOverlay(done, SaveActions({}, {}, {}, {})) } }
        compose.onNode(hasText("Rename") and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TC-UI-1 save sheet for the first clip`() = overlay("save-first") {
        SaveOverlay(done.copy(clip = rows[0].copy(title = null, author = null, thumbPath = null, durationMs = null, metaState = MetaState.PENDING), firstEver = true), SaveActions({}, {}, {}, {}))
    }

    @Test
    fun `TC-UI-1 save sheet for a watched clip`() = overlay("save-again") {
        SaveOverlay(done.copy(clip = rows[1].copy(watchState = WatchState.WATCHED), alreadySaved = true), SaveActions({}, {}, {}, {}))
    }

    @Test
    fun `TC-UI-1 save sheet without a link`() = overlay("save-rejected") { SaveOverlay(SaveUiState.Rejected(ErrorCode.NO_LINK), SaveActions({}, {}, {}, {})) }

    @Test
    fun `TC-UI-1 delete dialog`() = overlay("delete-dialog") { DeleteDialog(DeleteQuestion(listOf(1, 2, 3), 212_000_000, true), "212 MB") {} }

    /** Sheets and dialogs are windows of their own, so the whole screen is pictured. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun overlay(name: String, dark: Boolean = false, fontScale: Float = 1f, rtl: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.FontScale(fontScale) then
                    DeviceConfigurationOverride.LayoutDirection(if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr),
            ) {
                ClipTiffinTheme(darkTheme = dark, reducedMotion = true) {
                    Box(Modifier.fillMaxSize().background(Color.Gray))
                    content()
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("$name.png")
    }
}
