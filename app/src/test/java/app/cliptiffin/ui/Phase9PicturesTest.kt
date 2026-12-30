package app.cliptiffin.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.Look
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.Platform
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.data.LicencePart
import app.cliptiffin.data.Licences
import app.cliptiffin.data.Settings
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.library.LibraryActions
import app.cliptiffin.ui.library.LibraryScreen
import app.cliptiffin.ui.library.LibraryUiState
import app.cliptiffin.ui.settings.AskWordBody
import app.cliptiffin.ui.settings.EngineCheck
import app.cliptiffin.ui.settings.EngineRow
import app.cliptiffin.ui.settings.EngineUiState
import app.cliptiffin.ui.settings.GroqSheet
import app.cliptiffin.ui.settings.DeleteEverythingDialog
import app.cliptiffin.ui.settings.LanguagePicker
import app.cliptiffin.ui.settings.LibraryFileUiState
import app.cliptiffin.ui.settings.LicenceScreen
import app.cliptiffin.ui.settings.LicencesScreen
import app.cliptiffin.ui.settings.QualityPicker
import app.cliptiffin.ui.settings.SettingsActions
import app.cliptiffin.ui.settings.SettingsScreen
import app.cliptiffin.ui.settings.ThemePicker
import app.cliptiffin.ui.settings.WipeUiState
import app.cliptiffin.ui.storage.StorageActions
import app.cliptiffin.ui.storage.StorageScreen
import app.cliptiffin.ui.storage.StorageUiState
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.ui.theme.ClipTiffinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The screens of phase 9: S-14, S-09, S-10, the delete-everything question and the library's clean-up card. */
@RunWith(RobolectricTestRunner::class)
class Phase9PicturesTest {

    @get:Rule
    val compose = createComposeRule()

    /** Reads a suspending value for a test's set-up: the value is kept, the test scheduler runs the read to its end. */
    private fun <T> read(block: suspend () -> T): T {
        var value: T? = null
        runTest { value = block() }
        return checkNotNull(value)
    }

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val light = listOf(Look.LIGHT, Look.DARK)
    private val lightOnly = listOf(Look.LIGHT)
    private val languages = listOf("en", "bn", "hi", "ar")
    private val licences = Licences(ApplicationProvider.getApplicationContext<android.content.Context>().assets, AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined))
    private val parts: List<LicencePart> by lazy { read { licences.parts() } }

    // --- S-14 ---

    private fun storage(name: String, state: StorageUiState, looks: List<Look> = Look.everywhere) =
        compose.matchesLooks(name, looks) { StorageScreen(state, StorageActions()) }

    @Test
    fun `TC-UI-1 storage with five files`() = storage(
        "storage",
        StorageUiState(usage = Samples.settings.usage, files = Samples.storedFiles, rule = CleanupRule.DAYS_7, watchedClips = 3, watchedFiles = 4, watchedBytes = 560_000_000, textBytes = 1_300_000),
    )

    @Test
    fun `TC-UI-1 storage with a failed removal`() = storage(
        "storage-failed",
        StorageUiState(usage = Samples.settings.usage, files = Samples.storedFiles, failed = ErrorCode.DELETE_FAILED),
        light,
    )

    @Test
    fun `TC-UI-1 storage with nothing stored`() = storage("storage-empty", StorageUiState(usage = Samples.settings.usage, files = emptyList(), textBytes = 1_300_000), lightOnly)

    @Test
    fun `TC-UI-1 storage with nothing stored and the switch on`() = storage(
        "storage-empty-on",
        StorageUiState(usage = Samples.settings.usage, files = emptyList(), rule = CleanupRule.DAYS_7),
        lightOnly,
    )

    @Test
    @Config(qualifiers = "w840dp-h900dp-land")
    fun `TC-UI-1 storage on a wide window, the files side by side`() = storage(
        "storage-wide",
        StorageUiState(usage = Samples.settings.usage, files = Samples.storedFiles, rule = CleanupRule.DAYS_7, watchedClips = 3, watchedFiles = 4, watchedBytes = 560_000_000, textBytes = 1_300_000),
        lightOnly,
    )

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 storage on its side`() = storage(
        "storage-landscape",
        StorageUiState(usage = Samples.settings.usage, files = Samples.storedFiles, rule = CleanupRule.DAYS_7, watchedClips = 3, watchedFiles = 4, watchedBytes = 560_000_000, textBytes = 1_300_000),
        listOf(Look.LARGE_TEXT),
    )

    @Test
    fun `TC-UI-1 storage before the files are known`() = compose.matchesLooks("storage-loading", lightOnly, afterMs = 500) { StorageScreen(StorageUiState(), StorageActions()) }

    // --- S-09 ---

    @Test
    fun `TC-UI-1 settings page`() = compose.matchesLooks("settings") {
        SettingsScreen(PaddingValues(), "0.4.0 (42)", Samples.settings, LibraryFileUiState(), languages, SettingsActions())
    }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 settings page on its side`() = compose.matchesLooks("settings-landscape", listOf(Look.LARGE_TEXT)) {
        SettingsScreen(PaddingValues(), "0.4.0 (42)", Samples.settings, LibraryFileUiState(), languages, SettingsActions())
    }

    @Test
    fun `TC-UI-1 settings quality sheet`() = compose.matchesLooks("settings-quality", light, sheet = true, window = true) {
        QualityPicker(Samples.settings.settings, { _, _ -> }, {})
    }

    @Test
    fun `TC-UI-1 settings language sheet`() = compose.matchesLooks("settings-language", light, sheet = true, window = true) {
        LanguagePicker("bn", languages, {}, {})
    }

    @Test
    fun `TC-UI-1 settings theme sheet`() = compose.matchesLooks("settings-theme", light, sheet = true, window = true) {
        ThemePicker(ThemeChoice.DARK, {}, {})
    }

    // A sheet has a window of its own, which takes the size of the text from the phone and not from the test's override.
    @Test
    @Config(fontScale = 2f)
    fun `TC-UI-1 settings quality sheet at large text`() = compose.matchesLooks("settings-quality", listOf(Look.LARGE_TEXT), sheet = true, window = true) {
        QualityPicker(Samples.settings.settings, { _, _ -> }, {})
    }

    @Test
    @Config(fontScale = 2f)
    fun `TC-UI-1 settings theme sheet at large text`() = compose.matchesLooks("settings-theme", listOf(Look.LARGE_TEXT), sheet = true, window = true) {
        ThemePicker(ThemeChoice.DARK, {}, {})
    }

    @Test
    fun `TC-UI-1 settings Groq sheet with Groq on`() = compose.matchesLooks("settings-groq", light, sheet = true, window = true) {
        GroqSheet({}, {}, {})
    }

    // Taller than a phone: all eight rows have to be in the picture.
    @Config(qualifiers = "+h1200dp")
    @Test
    fun `TC-UI-1 settings engine in all eight states`() = compose.matchesLooks("settings-engine", lightOnly) {
        val states = listOf(
            EngineUiState(),                                                        // checking, no version yet
            EngineUiState("2026.12.12", 0, EngineCheck.CHECKING),
            EngineUiState("2026.12.12", null),                                      // never checked
            EngineUiState("2026.12.12", 0),                                         // checked earlier
            EngineUiState("2026.12.12", 0, EngineCheck.UPDATED),
            EngineUiState("2026.12.12", 0, EngineCheck.LATEST),
            EngineUiState("2026.12.12", 0, EngineCheck.FAILED),
            EngineUiState("2026.12.12", 0, cannotStart = true),
        )
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            states.forEach { EngineRow(it, {}, index = 0, count = 1) }
        }
    }

    // --- S-14 and S-09 as one question: delete everything ---

    @Test
    fun `TC-UI-1 delete everything, with the word typed`() = compose.matchesLooks("wipe", Look.everywhere, sheet = true) {
        AskWordBody({}, {}, {}, typedAtStart = "DELETE")
    }

    @Test
    fun `TC-UI-1 delete everything, files remain`() = compose.matchesLooks("wipe-rest", lightOnly, window = true) {
        DeleteEverythingDialog(asking = false, wipe = WipeUiState.FilesRemain(2), onExport = {}, onDelete = {}, onClose = {})
    }

    @Test
    fun `TC-UI-1 delete everything, working`() = compose.matchesLooks("wipe-working", lightOnly, window = true) {
        DeleteEverythingDialog(asking = false, wipe = WipeUiState.Working, onExport = {}, onDelete = {}, onClose = {})
    }

    // --- S-10 ---

    @Test
    fun `TC-UI-1 licences list`() = compose.matchesLooks("licences", Look.everywhere) {
        LicencesScreen(parts, onOpen = {}, onBack = {})
    }

    @Test
    fun `TC-UI-1 licence of the Python part`() = compose.matchesLooks("licence", listOf(Look.LIGHT, Look.LARGE_TEXT, Look.RTL)) {
        val python = parts.first { it.name == "Python" }
        LicenceScreen(python, read { licences.lines(python) }, onProject = {}, onBack = {})
    }

    // --- the library's clean-up card ---

    @Test
    fun `TC-UI-1 library with the clean-up card`() = compose.matchesLooks("library-offer", Look.everywhere) {
        val rows = listOf(Samples.ridge, Samples.basil, Samples.arabic)
        val state = LibraryUiState.Ready(
            LibraryFilter(), mapOf(LibraryTab.NOT_WATCHED to rows.size), emptyList(), rows, null, null, emptySet(), false, offerCleanup = true,
        )
        LibraryScreen(state, 0, false, LibraryActions(), PaddingValues())
    }
}
