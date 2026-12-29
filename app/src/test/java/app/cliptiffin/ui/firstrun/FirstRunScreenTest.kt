package app.cliptiffin.ui.firstrun

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.cliptiffin.core.Platform
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirstRunScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `TC-FST-2 a button for each app that is installed, and Start for none`() {
        var installed by mutableStateOf(listOf(Platform.YOUTUBE, Platform.FACEBOOK))
        val asked = mutableListOf<String>()
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { FirstRunScreen(installed, { asked += "$it" }, { asked += "paste" }, { asked += "start" }) }
        }
        compose.onNodeWithText("Open Facebook").performScrollTo().performClick()
        compose.onAllNodesWithText("Start").assertCountEquals(0)
        compose.runOnIdle { installed = listOf(Platform.YOUTUBE) }
        compose.onAllNodesWithText("Open Facebook").assertCountEquals(0)
        compose.onNodeWithText("Open YouTube").performScrollTo().performClick()
        compose.runOnIdle { installed = emptyList() }
        compose.onAllNodesWithText("Open YouTube").assertCountEquals(0)
        compose.onNodeWithText("Start").performScrollTo().performClick()
        compose.onNodeWithText("Paste a link instead").performScrollTo().performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("FACEBOOK", "YOUTUBE", "start", "paste").inOrder() }
    }
}
