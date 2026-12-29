package app.cliptiffin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.testing.saveDeviceScreenshot
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun appStartsAndShowsTheLibrary() {
        assertThat(FakeClock(time = 1).now()).isEqualTo(1)
        compose.onNodeWithText("Nothing saved yet").assertIsDisplayed()
        compose.onRoot().saveDeviceScreenshot("library")
    }
}
