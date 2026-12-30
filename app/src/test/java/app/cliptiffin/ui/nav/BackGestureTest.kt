package app.cliptiffin.ui.nav

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** TC-UI-5: the back gesture from a clip. The clip page and the list never lie over each other, and it ends quickly. */
@RunWith(RobolectricTestRunner::class)
class BackGestureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: AppNavState
    private var background = Color.Unspecified

    /** The list is green all over and the clip page red, so what shows of each can be measured. */
    private fun openClip() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = false) {
                background = MaterialTheme.colorScheme.background
                state = rememberAppNavState()
                val list: @Composable () -> Unit = {
                    Column(Modifier.fillMaxSize().background(Color.Green)) {
                        Text("list")
                        Box(Modifier.size(120.dp, 68.dp).sharedPicture(3))
                    }
                }
                AppNav(state, { _, _ -> list() }, {}) {
                    screen<Route.Clip> {
                        Column(Modifier.fillMaxSize().background(Color.Red)) {
                            Box(Modifier.fillMaxWidth().height(230.dp).sharedPicture(3))
                            Text("clip page")
                        }
                    }
                }
            }
        }
        compose.runOnIdle { state.open(Route.Clip(3)) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private val back get() = compose.activity.onBackPressedDispatcher
    private fun event(progress: Float) = BackEventCompat(0f, 400f, progress, BackEventCompat.EDGE_LEFT)

    private fun drag(from: Float, to: Float) {
        if (from == 0f) compose.runOnIdle { back.dispatchOnBackStarted(event(0f)) }
        compose.runOnIdle { back.dispatchOnBackProgressed(event(to)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
    }

    private fun there(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** How much of the clip page and of the list shows in the middle of the screen: 0 is nothing, 1 is all. */
    private fun showing(): Pair<Float, Float> {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val seen = pixels[pixels.width / 2, pixels.height / 2]
        // Over the light background, red takes the blue away and so does green; each leaves its own colour in place.
        return (background.green - seen.green).coerceAtLeast(0f) / background.green to (background.red - seen.red).coerceAtLeast(0f) / background.red
    }

    private fun letGo(): Long {
        compose.runOnIdle { back.onBackPressed() }
        val start = compose.mainClock.currentTime
        while (there("clip page") && compose.mainClock.currentTime - start < 5_000) compose.mainClock.advanceTimeByFrame()
        return compose.mainClock.currentTime - start
    }

    @Test
    fun `TC-UI-5 wherever the gesture is held, only one of the two screens shows`() {
        openClip()
        var before = 0f
        for (step in 1..19) {
            drag(before, step / 20f)
            before = step / 20f
            val (page, list) = showing()
            assertThat(minOf(page, list)).isLessThan(0.02f)
        }
        assertThat(showing().second).isGreaterThan(0.95f)
        assertThat(there("list")).isTrue()
    }

    @Test
    fun `TC-UI-5 after a short swipe the clip page is gone in a third of a second`() {
        openClip()
        drag(0f, 0.1f)
        assertThat(letGo()).isAtMost(350)
        assertThat(there("list")).isTrue()
    }

    @Test
    fun `TC-UI-5 the back button is as quick`() {
        openClip()
        assertThat(letGo()).isAtMost(350)
    }

    @Test
    fun `TC-UI-5 a gesture that is taken back leaves the clip page as it was`() {
        openClip()
        drag(0f, 0.6f)
        compose.runOnIdle { back.dispatchOnBackCancelled() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        assertThat(showing().first).isGreaterThan(0.95f)
        assertThat(there("list")).isFalse()
        assertThat(state.controller.currentBackStack.value).hasSize(3)
    }
}
