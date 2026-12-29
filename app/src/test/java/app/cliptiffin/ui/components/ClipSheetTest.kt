package app.cliptiffin.ui.components

import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class ClipSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private var height by mutableStateOf(200.dp)
    private var closed = 0

    private fun open(at: Dp) {
        height = at
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                if (closed == 0) ClipSheet({ closed++ }) { Box(Modifier.fillMaxWidth().height(height).testTag("content")) }
            }
        }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun `TC-UI-2 one Back closes a sheet that grew and shrank with the keyboard`() {
        open(at = 200.dp)
        height = 420.dp
        compose.waitForIdle()
        height = 200.dp
        compose.waitForIdle()
        back()
        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun `TC-UI-2 a tall sheet opens whole, and one Back closes it`() {
        open(at = 600.dp)
        val content = compose.onNodeWithTag("content").getUnclippedBoundsInRoot()
        assertThat(content.bottom.value).isAtMost(SCREEN_HEIGHT)
        back()
        assertThat(closed).isEqualTo(1)
    }

    private companion object {
        const val SCREEN_HEIGHT = 915f                                  // robolectric.properties
    }
}
