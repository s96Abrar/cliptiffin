package app.cliptiffin.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.cliptiffin.R
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UndoHostTest {

    @get:Rule
    val compose = createComposeRule()
    private val clock = FakeClock()
    private var factor = 1
    private val messages = Messages(clock, CoroutineScope(Dispatchers.Unconfined)) { it * factor }
    private var undone = 0

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                val host = remember { SnackbarHostState() }
                UndoHost(messages, host)
                ClipSnackbarHost(host)
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun pass(ms: Long) {
        repeat(2) { compose.mainClock.advanceTimeByFrame() }        // the bar has to appear before time goes by
        clock.advanceBy(ms)
        compose.mainClock.advanceTimeBy(ms)
    }

    @Test
    fun `TC-DEL-1 Undo stays ten seconds and works once`() {
        show()
        messages.showUndo(Words.counted(R.plurals.snack_n_deleted, 5)) { undone++ }
        pass(9_500)
        val message = messages.current.value!!
        compose.onNodeWithText("Undo").performClick()
        pass(100)
        messages.tapped(message)
        assertThat(undone).isEqualTo(1)
        assertThat(messages.current.value).isNull()
    }

    @Test
    fun `gone after ten seconds, or later when the phone's settings say so`() {
        show()
        messages.showUndo(Words.text(R.string.snack_marked_watched)) { undone++ }
        pass(10_100)
        assertThat(messages.current.value).isNull()
        factor = 3
        assertThat(messages.undoMs).isEqualTo(30_000)
        messages.showUndo(Words.text(R.string.snack_marked_watched)) { undone++ }
        pass(25_000)
        compose.onNodeWithText("Marked as watched").assertExists()
        pass(6_000)
        assertThat(messages.current.value).isNull()
        assertThat(undone).isEqualTo(0)
    }

    @Test
    fun `a new message replaces the old one`() {
        show()
        messages.showUndo(Words.text(R.string.snack_marked_watched)) {}
        pass(500)
        messages.show(Words.text(R.string.import_nothing_new), Words.counted(R.plurals.snack_import_skipped, 2))
        pass(500)
        compose.onAllNodesWithText("Marked as watched").assertCountEquals(0)
        assertThat(messages.current.value!!.action).isNull()
        pass(5_000)
        assertThat(messages.current.value).isNull()
    }
}
