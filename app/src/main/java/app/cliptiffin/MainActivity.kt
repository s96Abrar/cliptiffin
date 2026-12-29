package app.cliptiffin

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.CreationExtras
import app.cliptiffin.ui.ClipTiffinRoot
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.withoutIntentExtras

class MainActivity : ComponentActivity() {
    private var clipToOpen by mutableStateOf<Long?>(null)
    private var openDownloads by mutableStateOf(false)

    override val defaultViewModelCreationExtras: CreationExtras
        get() = super.defaultViewModelCreationExtras.withoutIntentExtras()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Restored: the clip was opened before, and the owner may have gone on since.
        if (savedInstanceState == null) read(intent)
        enableEdgeToEdge()
        // The app's own bar already gives the three buttons a calm background.
        window.isNavigationBarContrastEnforced = false
        setContent {
            ClipTiffinTheme {
                ClipTiffinRoot((application as ClipTiffinApp).container, clipToOpen, openDownloads) {
                    clipToOpen = null
                    openDownloads = false
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        clipToOpen = intent.clip()
        openDownloads = clipToOpen == null && intent.action == DOWNLOADS
    }

    /** Any app can start this one, so anything can be in here. The worst a number does is show one of the owner's own clips. */
    private fun Intent.clip(): Long? = try {
        getLongExtra(CLIP, 0).takeIf { it > 0 }
    } catch (_: RuntimeException) {
        null
    }

    companion object {
        private const val CLIP = "app.cliptiffin.CLIP"
        private const val DOWNLOADS = "app.cliptiffin.DOWNLOADS"

        fun openingClip(context: Context, clipId: Long): Intent = Intent(context, MainActivity::class.java)
            .putExtra(CLIP, clipId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** For the notifications: the list of downloads. */
        fun openingDownloads(context: Context): Intent = Intent(context, MainActivity::class.java)
            .setAction(DOWNLOADS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
