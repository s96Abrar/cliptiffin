package app.cliptiffin.ui.nav

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FloatingBarTest {

    @get:Rule
    val compose = createComposeRule()

    /** TC-UI-7: what looks out below the bar is out of reach for a finger and for a screen reader. */
    @Test
    fun `a row below the bar can't be tapped and isn't read out`() {
        var taps = 0
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.testTag("free").fillMaxWidth().height(48.dp).clickable { taps++ })
                    Box(Modifier.testTag("below").align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).clickable { taps++ })
                    FloatingBar(rememberBehindBar(), Modifier.align(Alignment.BottomCenter)) { Box(Modifier.fillMaxWidth().height(64.dp)) }
                }
            }
        }
        // For something that is covered Compose gives an empty answer.
        fun read(tag: String) = view.accessibilityNodeProvider.createAccessibilityNodeInfo(compose.onNodeWithTag(tag).fetchSemanticsNode().id)?.className

        compose.onNodeWithTag("free").performTouchInput { click() }
        assertThat(taps).isEqualTo(1)
        assertThat(read("free")).isNotNull()

        compose.onNodeWithTag("below").performTouchInput { click() }
        assertThat(taps).isEqualTo(1)
        assertThat(read("below")).isNull()
    }
}
