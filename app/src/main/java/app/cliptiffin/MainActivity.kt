package app.cliptiffin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import app.cliptiffin.core.JobType
import app.cliptiffin.ui.ClipTiffinRoot
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.theme.isDark
import app.cliptiffin.ui.withoutIntentExtras

/** What the save sheet or a notification asked the app to show. */
sealed interface Opening {
    data object Downloads : Opening
    data class Clip(val clipId: Long) : Opening
    data class Play(val clipId: Long, val soundOnly: Boolean) : Opening
    data class Read(val clipId: Long) : Opening
    data class Share(val clipId: Long, val type: JobType) : Opening
}

class MainActivity : ComponentActivity() {
    private var toOpen by mutableStateOf<Opening?>(null)

    override val defaultViewModelCreationExtras: CreationExtras
        get() = super.defaultViewModelCreationExtras.withoutIntentExtras()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Restored: the clip was opened before, and the owner may have gone on since.
        if (savedInstanceState == null) toOpen = read(intent)
        enableEdgeToEdge()
        val container = (application as ClipTiffinApp).container
        setContent {
            val theme by container.theme.collectAsStateWithLifecycle()
            ClipTiffinTheme(isDark(theme)) {
                ClipTiffinRoot(container, toOpen) { toOpen = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        toOpen = read(intent)
    }

    companion object {
        private const val CLIP = "app.cliptiffin.CLIP"
        private const val DOWNLOADS = "app.cliptiffin.DOWNLOADS"
        private const val PLAY_VIDEO = "app.cliptiffin.PLAY_VIDEO"
        private const val PLAY_AUDIO = "app.cliptiffin.PLAY_AUDIO"
        private const val READ_TEXT = "app.cliptiffin.READ_TEXT"
        private const val SHARE_VIDEO = "app.cliptiffin.SHARE_VIDEO"
        private const val SHARE_AUDIO = "app.cliptiffin.SHARE_AUDIO"
        private const val SHARE_TEXT = "app.cliptiffin.SHARE_TEXT"

        /** The activity-alias in the manifest: a second name for this activity, and not exported. */
        private const val OWN_DOOR = "app.cliptiffin.FromNotification"

        private const val FLAGS = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

        fun openingClip(context: Context, clipId: Long): Intent = Intent(context, MainActivity::class.java).putExtra(CLIP, clipId).addFlags(FLAGS)

        /** For the notifications: the list of downloads. */
        fun openingDownloads(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(DOWNLOADS).addFlags(FLAGS)

        /** "Play" in a notification. The action differs for each thing to do, or Android would take two PendingIntents for one. */
        fun playing(context: Context, clipId: Long, soundOnly: Boolean): Intent = ownDoor(context, if (soundOnly) PLAY_AUDIO else PLAY_VIDEO, clipId)

        /** "Read" in a notification. */
        fun reading(context: Context, clipId: Long): Intent = ownDoor(context, READ_TEXT, clipId)

        /** "Share" in a notification. */
        fun sharing(context: Context, clipId: Long, type: JobType): Intent {
            val action = when (type) {
                JobType.VIDEO -> SHARE_VIDEO
                JobType.AUDIO -> SHARE_AUDIO
                JobType.TRANSCRIPT -> SHARE_TEXT
            }
            return ownDoor(context, action, clipId)
        }

        private fun ownDoor(context: Context, action: String, clipId: Long) =
            Intent(action).setComponent(ComponentName(context, OWN_DOOR)).putExtra(CLIP, clipId).addFlags(FLAGS)

        /**
         * Any app can start this activity, so anything can be in here. The worst a number does is show one of the owner's own
         * clips. Playing and sharing only count when they come through [ownDoor], which no other app can open.
         */
        @VisibleForTesting internal fun read(intent: Intent): Opening? {
            val clip = try {
                intent.getLongExtra(CLIP, 0).takeIf { it > 0 }
            } catch (_: RuntimeException) {
                null
            }
            if (clip == null) return if (intent.action == DOWNLOADS) Opening.Downloads else null
            if (intent.component?.className != OWN_DOOR) return Opening.Clip(clip)
            return when (intent.action) {
                PLAY_VIDEO -> Opening.Play(clip, soundOnly = false)
                PLAY_AUDIO -> Opening.Play(clip, soundOnly = true)
                READ_TEXT -> Opening.Read(clip)
                SHARE_TEXT -> Opening.Share(clip, JobType.TRANSCRIPT)
                SHARE_VIDEO -> Opening.Share(clip, JobType.VIDEO)
                SHARE_AUDIO -> Opening.Share(clip, JobType.AUDIO)
                else -> Opening.Clip(clip)
            }
        }
    }
}
