package app.cliptiffin.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.cliptiffin.Look
import app.cliptiffin.core.WatchState
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.nav.AppNav
import app.cliptiffin.ui.nav.Tab
import app.cliptiffin.ui.nav.rememberAppNavState
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The parts put together as in the mockups, for the owner to look at. Each goes when its real screen has pictures. */
@RunWith(RobolectricTestRunner::class)
class SampleScreensTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val lightAndDark = listOf(Look.LIGHT, Look.DARK)

    @Test
    fun library() = compose.matchesLooks("sample-library", Look.entries) { InShell(Tab.LIBRARY) { SampleLibrary(it) } }

    @Test
    fun watching() = compose.matchesLooks("sample-watching", lightAndDark) { InShell(Tab.LIBRARY) { SampleLibrary(it, watching = true) } }

    @Test
    fun downloads() = compose.matchesLooks("sample-downloads", lightAndDark) { InShell(Tab.DOWNLOADS) { SampleDownloads(it) } }

    @Test
    @Config(qualifiers = "+land")
    fun landscape() = compose.matchesLooks("sample-library-landscape", lightAndDark) { InShell(Tab.LIBRARY) { SampleLibrary(it) } }

    @Test
    fun `clip while loading`() = compose.matchesLooks("sample-clip-loading", lightAndDark) {
        SampleClip(Samples.biryani.copy(slots = Samples.slots()), WatchState.NOT_WATCHED, workingSlots(), { 62 })
    }

    @Test
    fun `clip on this phone`() = compose.matchesLooks("sample-clip-stored", Look.entries) { SampleClip(Samples.redis, WatchState.WATCHING, storedSlots()) }

    @Test
    fun sheet() = overlay("sample-sheet") { ClipSheet({}) { SampleShareSheet() } }

    @Test
    fun dialog() = overlay("sample-dialog") {
        ConfirmDialog("Delete this clip?", "Its files are removed too, also from your gallery. That frees 212 MB.", "Delete clip", {}, {}, danger = true)
    }

    /** Sheets and dialogs are windows of their own, so the whole screen is pictured. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun overlay(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                SampleClip(Samples.redis, WatchState.WATCHING, storedSlots())
                content()
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("$name.png")
    }

    @Composable
    private fun InShell(tab: Tab, content: @Composable (PaddingValues) -> Unit) {
        val state = rememberAppNavState()
        if (state.tab != tab) state.openTab(tab)
        AppNav(state, { _, padding -> content(padding) }, {}) {}
    }
}
