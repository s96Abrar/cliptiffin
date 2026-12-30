package app.cliptiffin.share

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.CreationExtras
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.MainActivity
import app.cliptiffin.R
import app.cliptiffin.ui.save.SaveActions
import app.cliptiffin.ui.save.SaveOverlay
import app.cliptiffin.ui.save.SaveViewModel
import app.cliptiffin.ui.save.pastedText
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.theme.isDark
import app.cliptiffin.ui.viewModelFactory
import app.cliptiffin.ui.withoutIntentExtras
import kotlinx.coroutines.launch

/** A see-through window over the app the owner comes from. It shows S-02, and leaves. */
abstract class SaveActivity : ComponentActivity() {

    protected val model: SaveViewModel by viewModels { viewModelFactory { container, saved -> container.saveViewModel(saved) } }

    override val defaultViewModelCreationExtras: CreationExtras
        get() = super.defaultViewModelCreationExtras.withoutIntentExtras()

    /** Said instead of the usual words when there was no link. */
    protected open val noLinkText: Int? get() = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSaving()
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val theme by (application as ClipTiffinApp).container.theme.collectAsStateWithLifecycle()
            ClipTiffinTheme(isDark(theme)) {
                SaveOverlay(state, remember { SaveActions(model::rename, ::openClip, ::watchAgain, ::finish) }, noLinkText?.let { getString(it) })
            }
        }
    }

    /** Runs before anything is drawn, so drawing never delays saving. */
    protected abstract fun startSaving()

    private fun openClip(id: Long) {
        startActivity(MainActivity.openingClip(this, id))
        finish()
    }

    private fun watchAgain(id: Long) {
        lifecycleScope.launch {
            val intent = model.watchAgain(id)
            // Nothing opens the link: the clip's own page says so and has "Copy link".
            if (intent != null && startSafely(intent)) return@launch finish()
            model.notWatched(id)
            openClip(id)
        }
    }

    override fun finish() {
        super.finish()
        // The sheet has slid out already.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}

/**
 * Takes a link from any app's share menu. Everybody on the phone can start this, so it looks at two texts and at
 * nothing else in the intent: no address, no file, no flag. TRD section 10.
 */
class ShareReceiverActivity : SaveActivity() {

    override fun startSaving() {
        val text = if (intent.action == Intent.ACTION_SEND) intent.textExtra(Intent.EXTRA_TEXT) else null
        model.save(text.orEmpty(), intent.textExtra(Intent.EXTRA_SUBJECT))
    }

    /** A broken or foreign object among the extras makes reading any of them throw. */
    private fun Intent.textExtra(name: String): String? = try {
        getCharSequenceExtra(name)?.take(SaveViewModel.MOST_TEXT)?.toString()
    } catch (_: RuntimeException) {
        null
    }
}

/** The launcher shortcut "Save copied link". Not exported: only the launcher starts it, in this app's name. */
class SaveCopiedActivity : SaveActivity() {
    private var looked = false

    override val noLinkText: Int get() = R.string.shortcut_nothing_copied

    /** Android gives the clipboard only to the window that has the focus. */
    override fun startSaving() = Unit

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || looked) return
        looked = true
        model.save(pastedText(this).orEmpty())
    }
}
