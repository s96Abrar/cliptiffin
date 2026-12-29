package app.cliptiffin.ui.components

import android.content.Context
import android.content.res.Resources
import android.view.accessibility.AccessibilityManager
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import app.cliptiffin.R
import app.cliptiffin.core.Clock
import app.cliptiffin.data.db.UNDO_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One sentence of a message. [count] picks the plural and fills it in; [word] and [word2] fill a text. */
data class Words(val id: Int, val count: Int? = null, val word: String? = null, val word2: String? = null) {
    fun text(resources: Resources): String = when {
        count != null -> resources.getQuantityString(id, count, count)
        word2 != null -> resources.getString(id, word, word2)
        word != null -> resources.getString(id, word)
        else -> resources.getString(id)
    }

    companion object {
        fun text(@StringRes id: Int, word: String? = null) = Words(id, word = word)
        fun counted(@PluralsRes id: Int, count: Int) = Words(id, count = count)
    }
}

/** What the bar at the bottom says. [until] is a time of the clock, so a turned phone doesn't start it again. */
class Message(val words: List<Words>, @param:StringRes val action: Int?, val until: Long, val onAction: suspend () -> Unit)

/**
 * The one message the app shows, whatever screen is open: deleting closes the clip screen, and Undo has to stay.
 * For the same reason what a button does runs in the app's own [scope], not in a screen's.
 */
class Messages(private val clock: Clock, private val scope: CoroutineScope, private val recommended: (Int) -> Int) {
    private val shown = MutableStateFlow<Message?>(null)
    val current: StateFlow<Message?> = shown.asStateFlow()

    /** How long Undo stays, for the clean-up that follows it. */
    val undoMs: Long get() = recommended(UNDO_MS.toInt()).toLong()

    fun show(vararg words: Words) = put(words.toList(), null, SHORT_MS) {}

    fun show(words: List<Words>, @StringRes action: Int, onAction: suspend () -> Unit) = put(words, action, ACTION_MS, onAction)

    fun showUndo(words: Words, onUndo: suspend () -> Unit) = put(listOf(words), R.string.action_undo, UNDO_MS.toInt(), onUndo)

    private fun put(words: List<Words>, action: Int?, ms: Int, onAction: suspend () -> Unit) {
        shown.value = Message(words, action, clock.now() + recommended(ms), onAction)
    }

    fun tapped(message: Message) {
        // Only once, also when two fingers are quick.
        if (shown.compareAndSet(message, null)) scope.launch { message.onAction() }
    }

    fun gone(message: Message) {
        shown.compareAndSet(message, null)
    }

    fun leftOf(message: Message): Long = message.until - clock.now()

    companion object {
        private const val SHORT_MS = 4_000
        private const val ACTION_MS = 6_000

        /** Longer when the owner asked for more time in the accessibility settings. */
        fun recommendedBy(context: Context): (Int) -> Int = { ms ->
            context.getSystemService(AccessibilityManager::class.java)
                .getRecommendedTimeoutMillis(ms, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS)
        }
    }
}

/** Brings [messages] into [host]. A new message replaces the one before. Once, beside the whole app. */
@Composable
fun UndoHost(messages: Messages, host: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(messages, host, resources) {
        messages.current.collectLatest { message ->
            if (message == null) return@collectLatest
            val result = withTimeoutOrNull(messages.leftOf(message).coerceAtLeast(0)) {
                host.showSnackbar(
                    message = message.words.joinToString(". ") { it.text(resources) },
                    actionLabel = message.action?.let(resources::getString),
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (result == SnackbarResult.ActionPerformed) messages.tapped(message) else messages.gone(message)
        }
    }
}
