package app.cliptiffin.ui.nav

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.cliptiffin.Look
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.downloads.DownloadsActions
import app.cliptiffin.ui.downloads.DownloadsScreen
import app.cliptiffin.ui.downloads.DownloadsUiState
import app.cliptiffin.ui.library.LibraryActions
import app.cliptiffin.ui.library.LibraryEmpty
import app.cliptiffin.ui.library.LibraryScreen
import app.cliptiffin.ui.library.LibraryUiState
import app.cliptiffin.ui.settings.LibraryFileUiState
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.settings.SettingsActions
import app.cliptiffin.ui.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ShellPicturesTest {

    @get:Rule
    val compose = createComposeRule()

    private val firstUse = LibraryUiState.Ready(LibraryFilter(), emptyMap(), emptyList(), emptyList(), LibraryEmpty.FIRST_USE, null, emptySet(), false)

    private fun pictures(name: String, tab: Tab, looks: List<Look>) = compose.matchesLooks(name, looks) {
        val state = rememberAppNavState()
        if (state.tab != tab) state.openTab(tab)
        AppNav(
            state,
            tabContent = { shown, padding ->
                when (shown) {
                    Tab.LIBRARY -> LibraryScreen(firstUse, 0, false, LibraryActions(), padding)
                    Tab.DOWNLOADS -> DownloadsScreen(DownloadsUiState(emptyList()), { null }, emptyMap(), false, true, DownloadsActions(), padding)
                    Tab.SETTINGS -> SettingsScreen(padding, "0.1.0 (42)", Samples.settings, LibraryFileUiState(), listOf("en", "bn"), SettingsActions())
                }
            },
            sheetContent = {},
            screens = {},
        )
    }

    @Test
    fun `TC-UI-1 library`() = pictures("shell-library", Tab.LIBRARY, Look.entries)

    @Test
    fun `TC-UI-1 downloads`() = pictures("shell-downloads", Tab.DOWNLOADS, listOf(Look.LIGHT, Look.DARK))

    @Test
    fun `TC-UI-1 settings`() = pictures("shell-settings", Tab.SETTINGS, listOf(Look.LIGHT, Look.DARK))

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 phone on its side`() = pictures("shell-landscape", Tab.LIBRARY, Look.entries)
}
