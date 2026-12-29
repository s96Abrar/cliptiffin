package app.cliptiffin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.cliptiffin.ui.downloads.DownloadsScreen
import app.cliptiffin.ui.library.LibraryScreen
import app.cliptiffin.ui.nav.AppNav
import app.cliptiffin.ui.nav.Tab
import app.cliptiffin.ui.nav.rememberAppNavState
import app.cliptiffin.ui.settings.SettingsScreen
import app.cliptiffin.ui.theme.ClipTiffinTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The app's own bar already gives the three buttons a calm background.
        window.isNavigationBarContrastEnforced = false
        setContent {
            ClipTiffinTheme {
                AppNav(
                    state = rememberAppNavState(),
                    tabContent = { tab, padding ->
                        when (tab) {
                            Tab.LIBRARY -> LibraryScreen(padding)
                            Tab.DOWNLOADS -> DownloadsScreen(padding)
                            Tab.SETTINGS -> SettingsScreen(padding, version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        }
                    },
                    // Each phase adds its sheets and pushed screens here.
                    sheetContent = {},
                    screens = {},
                )
            }
        }
    }
}
