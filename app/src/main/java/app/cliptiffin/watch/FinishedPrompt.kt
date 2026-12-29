package app.cliptiffin.watch

import android.content.Intent
import app.cliptiffin.core.Clock
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.share.OpenOutside
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Remembers which clip was opened in YouTube or Facebook, and says when to ask "Finished watching?". TRD section 9A.
 * The answer to "when" changes only in [appIsInFront], so a card never appears under the owner's finger.
 */
class FinishedPrompt(
    private val clips: ClipRepository,
    private val settings: SettingsRepository,
    private val outside: OpenOutside,
    private val clock: Clock,
) {
    private val cameBackAt = MutableStateFlow(0L)

    /** The clip to ask about, or null. */
    val clipToAsk: Flow<Long?> = combine(settings.settings.map { it.pendingFinish }, cameBackAt) { pending, now ->
        pending?.clipId?.takeIf { shouldAskFinished(pending, now) }
    }.distinctUntilChanged()

    fun appIsInFront() {
        cameBackAt.value = clock.now()
    }

    /**
     * What to start for watching the clip on its own site, or null when nothing can. It is written down before the
     * other app opens: Android may stop this app a moment later. A clip that is Watched already is never asked about.
     */
    suspend fun open(clipId: Long): Intent? {
        val clip = clips.clip(clipId).first() ?: return null
        val intent = outside.intent(clip) ?: return null
        remember(clip)
        clips.watch(listOf(clipId), WatchEvent.OPENED_OUTSIDE)
        return intent
    }

    private suspend fun remember(clip: ClipView) {
        val pending = if (clip.row.watchState == WatchState.WATCHED) null else PendingFinish(clip.row.id, clock.now())
        settings.update { it.copy(pendingFinish = pending) }
    }

    /** After an answer, a status set by hand, or a deleted clip. */
    suspend fun forget(clipIds: Collection<Long>) = settings.update {
        if (it.pendingFinish != null && it.pendingFinish.clipId in clipIds) it.copy(pendingFinish = null) else it
    }
}
