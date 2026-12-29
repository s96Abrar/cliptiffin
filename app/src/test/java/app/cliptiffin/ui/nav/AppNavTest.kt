package app.cliptiffin.ui.nav

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AppNavTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: AppNavState

    private fun show(tester: StateRestorationTester? = null, before: AppNavState.() -> Unit = {}) {
        val content = @Composable {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                state = rememberAppNavState()
                remember { state.apply(before) }
                AppNav(state, { tab, _ -> Text("tab ${tab.name}") }, { Text("sheet $it") }) {
                    screen<Route.Clip> { Text("clip") }
                }
            }
        }
        if (tester == null) compose.setContent { content() } else tester.setContent { content() }
    }

    private fun tab(name: String) = compose.onNode(hasText(name) and hasClickAction())

    @Test
    fun `TC-LIB-4 the tab and the open sheet survive process death`() {
        val tester = StateRestorationTester(compose)
        show(tester)
        tab("Downloads").performClick()
        compose.runOnIdle { state.open(Sheet.Quality(7)) }
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("tab DOWNLOADS").assertIsDisplayed()
        assertThat(state.sheet).isEqualTo(Sheet.Quality(7))
    }

    @Test
    fun `back goes from a tab to the library, and from there out of the app`() {
        show()
        tab("Settings").performClick()
        tab("Settings").assertIsSelected()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("tab LIBRARY").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertThat(compose.activity.isFinishing).isTrue() }
    }

    @Test
    fun `a pushed screen has no bar, and back returns to the same tab`() {
        show()
        tab("Downloads").performClick()
        compose.runOnIdle { state.open(Route.Clip(3)) }
        compose.onNodeWithText("clip").assertIsDisplayed()
        tab("Downloads").assertDoesNotExist()
        compose.runOnIdle { state.back() }
        compose.onNodeWithText("tab DOWNLOADS").assertIsDisplayed()
    }

    @Test
    fun `a notification can choose the tab before the first frame`() {
        show { openTab(Tab.DOWNLOADS) }
        compose.onNodeWithText("tab DOWNLOADS").assertIsDisplayed()
    }

    @Test
    fun `TC-UI-1 bar at the bottom of a phone held upright`() {
        show()
        assertThat(tab("Library").getUnclippedBoundsInRoot().top).isGreaterThan(800.dp)
    }

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 rail at the side of a phone on its side`() {
        show()
        assertThat(tab("Settings").getUnclippedBoundsInRoot().left).isLessThan(80.dp)
        assertThat(tab("Settings").getUnclippedBoundsInRoot().top).isLessThan(300.dp)
    }

    @Test
    fun `TC-SEL-1 another bar stands in while clips are selected`() {
        var selecting by mutableStateOf(true)
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                AppNav(rememberAppNavState(), { tab, _ -> Text("tab ${tab.name}") }, {}, barInstead = if (selecting) ({ Text("bar") }) else null) {}
            }
        }
        compose.onNodeWithText("bar").assertIsDisplayed()
        tab("Downloads").assertDoesNotExist()
        compose.runOnIdle { selecting = false }
        tab("Downloads").assertIsDisplayed()
    }

    @Test
    fun `a message is also seen on a pushed screen`() {
        show()
        compose.runOnIdle { state.open(Route.Clip(3)) }
        val showing = CoroutineScope(Dispatchers.Unconfined)
        compose.runOnIdle { showing.launch { state.snackbars.showSnackbar("said") } }
        compose.onNodeWithText("said").assertIsDisplayed()
        showing.cancel()
    }
}
