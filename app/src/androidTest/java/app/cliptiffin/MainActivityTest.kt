package app.cliptiffin

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.saveDeviceScreenshot
import app.cliptiffin.testing.wait
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @Test
    fun appStartsAndShowsTheLibrary() = runTest {
        assertThat(FakeClock(time = 1).now()).isEqualTo(1)
        clean.firstRun(done = true)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.wait(hasText("Nothing saved yet"))
            compose.onRoot().saveDeviceScreenshot("library")
        }
    }
}
