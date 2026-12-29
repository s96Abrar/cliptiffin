package app.cliptiffin.ui.save

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.watch.FinishedPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SaveUiState {
    data object Saving : SaveUiState
    data class Done(val clip: ClipRow, val alreadySaved: Boolean, val firstEver: Boolean, val offline: Boolean) : SaveUiState

    /** NO_LINK, UNSUPPORTED_SITE or NOT_A_VIDEO; UNKNOWN when the database couldn't take it ("Couldn't save this link"). */
    data class Rejected(val code: ErrorCode) : SaveUiState
}

/** Saves one shared text and then follows the clip while its title and picture arrive. S-02 and S-13. */
class SaveViewModel(
    private val clips: ClipRepository,
    private val settings: SettingsRepository,
    private val network: NetworkMonitor,
    private val finished: FinishedPrompt,
    private val moved: MovedClips,
    /** The app's own scope: a link is saved also when the sheet is gone a moment later. */
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private sealed interface Answer {
        data class Kept(val clipId: Long, val already: Boolean, val first: Boolean) : Answer
        data class Refused(val code: ErrorCode) : Answer
    }

    // Android may stop the app behind the sheet and bring it back. The link must not be saved a second time then.
    private val answer = MutableStateFlow<Answer?>(
        saved.get<Long>(CLIP)?.let { Answer.Kept(it, saved[ALREADY] ?: false, saved[FIRST] ?: false) },
    )
    private var busy = false

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<SaveUiState> = answer.flatMapLatest { now ->
        when (now) {
            null -> flowOf(SaveUiState.Saving)
            is Answer.Refused -> flowOf(SaveUiState.Rejected(now.code))
            is Answer.Kept -> done(now)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SaveUiState.Saving)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun done(kept: Answer.Kept): Flow<SaveUiState> =
        // filterNotNull: a clip that disappears stays on the sheet as it was.
        combine(moved.follow(kept.clipId).flatMapLatest { clips.clip(it) }.filterNotNull(), network.state) { clip, net ->
            SaveUiState.Done(clip.row, kept.already, kept.first, offline = net == NetworkState.OFFLINE)
        }

    /** The first call saves; further ones do nothing until [again]. Call it before anything is drawn. */
    fun save(text: String, subject: String? = null) {
        if (busy || answer.value != null) return
        busy = true
        val firstEver = appScope.async { !settings.settings.first().firstSaveDone }
        val work = appScope.async {
            try {
                clips.save(text.take(MOST_TEXT), subject?.take(MOST_TEXT))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SaveResult.Rejected(ErrorCode.UNKNOWN)
            }
        }
        viewModelScope.launch {
            answer.value = when (val result = work.await()) {
                is SaveResult.Rejected -> Answer.Refused(result.code)
                is SaveResult.Saved -> keep(result.clipId, already = false, first = firstEver.await())
                is SaveResult.AlreadySaved -> keep(result.clipId, already = true, first = false)
            }
            busy = false
        }
    }

    private fun keep(clipId: Long, already: Boolean, first: Boolean): Answer {
        saved[CLIP] = clipId
        saved[ALREADY] = already
        saved[FIRST] = first
        if (first) appScope.launch { settings.update { it.copy(firstSaveDone = true) } }
        return Answer.Kept(clipId, already, first)
    }

    /** S-13: the text stays in the field and can be changed. */
    fun again() {
        if (answer.value is Answer.Refused) answer.value = null
    }

    fun rename(name: String) {
        val kept = answer.value as? Answer.Kept ?: return
        appScope.launch { clips.rename(moved.current(kept.clipId), name) }
    }

    /** What "Watch again" starts, or null when nothing can open the link. */
    suspend fun watchAgain(clipId: Long): Intent? = finished.open(clipId)

    /** The app that [watchAgain] named didn't start. */
    suspend fun notWatched(clipId: Long) = finished.notOpened(clipId)

    companion object {
        /** Another app decides how long a shared text is. */
        const val MOST_TEXT = 10_000
        private const val CLIP = "savedClip"
        private const val ALREADY = "alreadySaved"
        private const val FIRST = "firstEver"
    }
}
