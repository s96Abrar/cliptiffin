package app.cliptiffin.watch

import android.content.Intent
import app.cliptiffin.core.Clock
import app.cliptiffin.core.WatchState
import app.cliptiffin.core.isNotStored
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
 * Remembers which clip was opened in another app (YouTube, Facebook or the phone's player), and says when to ask "Finished watching?". TRD section 9A.
 * The answer to "when" changes only in [appIsInFront], so a card never appears under the owner's finger.
 */
class FinishedPrompt(
    private val clips: ClipRepository,
    private val settings: SettingsRepository,
    private val outside: OpenOutside,
    private val clock: Clock,
) {
    private val cameBackAt = MutableStateFlow(0L)

    /** How it was before the last [open], for [notOpened]. */
    private class Before(val clipId: Long, val state: WatchState, val openedAt: Long?, val pending: PendingFinish?)
    @Volatile private var before: Before? = null

    /** The clip to ask about, or null. */
    val clipToAsk: Flow<Long?> = combine(settings.settings.map { it.pendingFinish }, cameBackAt) { pending, now ->
        pending?.clipId?.takeIf { shouldAskFinished(pending, now) }
    }.distinctUntilChanged()

    fun appIsInFront() {
        cameBackAt.value = clock.now()
    }

    /**
     * What to start for watching the clip on its own site, or null when nothing can.
     */
    suspend fun open(clipId: Long, atSeconds: Int? = null): Intent? {
        before = null
        val clip = clips.clip(clipId).first() ?: return null
        val intent = outside.intent(clip, atSeconds) ?: return null
        opening(clip)
        return intent
    }

    /**
     * The clip is about to open in another app. It is written down before that: Android may stop this app a moment
     * later. A clip that is Watched already is never asked about.
     */
    suspend fun opening(clip: ClipView) = ifItCanBeStored {
        val id = clip.row.id
        before = Before(id, clip.row.watchState, clips.lastOpened(id), settings.settings.first().pendingFinish)
        remember(clip)
        clips.watch(listOf(id), WatchEvent.OPENED_OUTSIDE)
    }

    /**
     * The other app did not start after all: nothing was watched, so the status and the question are as before.
     */
    suspend fun notOpened(clipId: Long) {
        val was = before?.takeIf { it.clipId == clipId } ?: return
        before = null
        ifItCanBeStored {
            settings.update { it.copy(pendingFinish = was.pending) }
            clips.restoreWatch(mapOf(clipId to was.state))
            clips.restoreLastOpened(clipId, was.openedAt)
        }
    }

    /** On a full phone the clip still opens. Only the question afterwards is missing. */
    private suspend fun ifItCanBeStored(work: suspend () -> Unit) {
        try {
            work()
        } catch (e: Exception) {
            if (!e.isNotStored) throw e
        }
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
