package app.cliptiffin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cliptiffin.testing.matchesScreenshot
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.theme.clipColors
import org.robolectric.RuntimeEnvironment

/** The looks for pictures (TC-UI-1). [everywhere] is for every component and screen, [MEDIUM_TEXT] for key screens too. */
enum class Look(val dark: Boolean = false, val fontScale: Float = 1f, val rtl: Boolean = false) {
    LIGHT, DARK(dark = true), LARGE_TEXT(fontScale = 2f), RTL(rtl = true), MEDIUM_TEXT(fontScale = 1.3f);

    companion object {
        val everywhere = listOf(LIGHT, DARK, LARGE_TEXT, RTL)
    }
}

/**
 * Compares [content] in every [looks] with app/src/test/snapshots/[name]-<look>.png. Nothing moves in a picture.
 * [sheet]: what goes into a ClipSheet, on that sheet's own colour, or a picture shows edges that nobody sees on a phone.
 * [afterMs]: how long each look waits before its picture.
 * [window]: the content is a dialog or a sheet with its own window; the picture is that window alone. Large text reaches
 * it only from the phone: put `@Config(fontScale = 2f)` on the test, or it equals the light picture and proves nothing.
 */
fun ComposeContentTestRule.matchesLooks(name: String, looks: List<Look> = Look.everywhere, sheet: Boolean = false, window: Boolean = false, afterMs: Long = 0, content: @Composable () -> Unit) {
    var look by mutableStateOf(looks.first())
    // A window of its own ignores the size of the text below, so the phone of the test must have it.
    if (window) check(looks.all { it.fontScale == RuntimeEnvironment.getApplication().resources.configuration.fontScale })
    setContent {
        key(look) {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.FontScale(look.fontScale) then
                    DeviceConfigurationOverride.LayoutDirection(if (look.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr),
            ) {
                ClipTiffinTheme(darkTheme = look.dark, reducedMotion = true) {
                    Box(Modifier.testTag(TAG).fillMaxWidth().background(if (sheet) MaterialTheme.clipColors.raised else MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
    }
    looks.forEach {
        look = it
        waitForIdle()
        // For what appears only after a wait, such as the grey rows of a list that is slow to come.
        if (afterMs > 0) {
            mainClock.advanceTimeBy(afterMs)
            waitForIdle()
        }
        if (window) onNode(isDialog()).matchesScreenshot("$name-${it.name.lowercase()}")
        else onNodeWithTag(TAG).matchesScreenshot("$name-${it.name.lowercase()}")
    }
}

private const val TAG = "look"
