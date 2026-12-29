package app.cliptiffin.ui.player

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import app.cliptiffin.fakes.FakePlayer
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlayerScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private lateinit var view: View
    private var open by mutableStateOf(true)
    private val player by lazy { FakePlayer(lengthMs = 100_000).apply { showing(at = 50_000) } }

    private fun show(isVideo: Boolean = true) = compose.setContent {
        ClipTiffinTheme {
            view = LocalView.current
            if (open) PlayerScreen(PlayerUiState.Ready(Samples.ridge, isVideo, false), player, PlayerActions(onSpeed = player::setPlaybackSpeed))
        }
    }

    /** The player tells its news through the main thread's queue, which stands still like the clock. */
    private fun pass(ms: Long) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test
    fun `the screen stays on only while it plays, and not after leaving`() {
        show()
        compose.runOnIdle { assertThat(view.keepScreenOn).isFalse() }
        compose.onNode(hasContentDescription("Play")).performClick()
        compose.onNode(hasContentDescription("Pause")).assertIsDisplayed()
        compose.runOnIdle { assertThat(view.keepScreenOn).isTrue() }
        open = false
        compose.runOnIdle { assertThat(view.keepScreenOn).isFalse() }
    }

    @Test
    fun `controls hide after a while, a tap brings them back, and a pause keeps them`() {
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { player.play() }
        pass(1_000)
        compose.onNode(hasContentDescription("Pause")).assertIsDisplayed()
        pass(20_000)
        compose.onNode(hasContentDescription("Pause")).assertDoesNotExist()
        compose.onRoot().performTouchInput { click(topCenter.copy(y = height * 0.25f)) }
        pass(1_000)
        compose.onNode(hasContentDescription("Pause")).performClick()
        pass(20_000)
        compose.onNode(hasContentDescription("Play")).assertIsDisplayed()
    }

    @Test
    fun `sound only keeps its controls`() {
        show(isVideo = false)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { player.play() }
        pass(20_000)
        compose.onNode(hasContentDescription("Pause")).assertIsDisplayed()
    }

    @Test
    fun `ten seconds back and on, the slider and the speed`() {
        show()
        compose.onNode(hasContentDescription("Back 10 seconds")).performClick()
        compose.runOnIdle { assertThat(player.currentPosition).isEqualTo(40_000) }
        compose.onNode(hasContentDescription("Forward 10 seconds")).performClick()
        compose.runOnIdle { assertThat(player.currentPosition).isEqualTo(50_000) }
        // TalkBack says the time and not a percentage.
        compose.onNode(hasContentDescription("50 seconds", substring = true)).performSemanticsAction(SemanticsActions.SetProgress) { it(80_000f) }
        compose.runOnIdle { assertThat(player.currentPosition).isEqualTo(80_000) }

        compose.onNode(hasContentDescription("Speed") and hasStateDescription("1×")).performClick()
        compose.onNode(hasText("1×") and hasContentDescription("Speed").not()).assertIsSelected()
        compose.onNode(hasText("1.5×")).performClick()
        compose.runOnIdle { assertThat(player.playbackParameters.speed).isEqualTo(1.5f) }
        compose.onNode(hasContentDescription("Speed") and hasStateDescription("1.5×")).assertIsDisplayed()
    }
}
