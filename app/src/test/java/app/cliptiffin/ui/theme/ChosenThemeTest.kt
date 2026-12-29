package app.cliptiffin.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import app.cliptiffin.core.ThemeChoice
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ChosenThemeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun check(phoneIsDark: Boolean) {
        var choice by mutableStateOf(ThemeChoice.SYSTEM)
        var dark: Boolean? = null
        rule.setContent { dark = rule.activity.isDark(choice) }
        for ((next, expected) in listOf(ThemeChoice.SYSTEM to phoneIsDark, ThemeChoice.DARK to true, ThemeChoice.LIGHT to false, ThemeChoice.SYSTEM to phoneIsDark)) {
            choice = next
            rule.waitForIdle()
            assertThat(dark).isEqualTo(expected)
            val bars = rule.runOnUiThread { WindowCompat.getInsetsController(rule.activity.window, rule.activity.window.decorView).run { isAppearanceLightStatusBars to isAppearanceLightNavigationBars } }
            assertThat(bars).isEqualTo(!expected to !expected)
        }
    }

    @Test
    fun `TC-SET-1 the theme on a light phone`() = check(phoneIsDark = false)

    @Test
    @Config(qualifiers = "+night")
    fun `TC-SET-1 the theme on a dark phone`() = check(phoneIsDark = true)
}
