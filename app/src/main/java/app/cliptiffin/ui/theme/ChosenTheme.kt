package app.cliptiffin.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.cliptiffin.core.ThemeChoice

/** Is this window dark, by the owner's choice in Settings? The clock and the battery in the system bars follow it. */
@Composable
fun ComponentActivity.isDark(choice: ThemeChoice): Boolean {
    val dark = when (choice) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    LaunchedEffect(dark) {
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(bars, bars)
        // The app's own bar already gives the three buttons a calm background.
        window.isNavigationBarContrastEnforced = false
    }
    return dark
}

/**
 * Android 12 and later remember the choice, so the empty window at the next start has the right colour already. Before that,
 * the first moment has the phone's colour.
 */
fun Context.rememberInAndroid(choice: ThemeChoice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (choice) {
            ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )
}
