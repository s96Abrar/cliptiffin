package app.cliptiffin.ui.clip

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.MovedClips
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.library.deleteWithUndo
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.WatchEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ClipUiState {
    data object Loading : ClipUiState
    data object Gone : ClipUiState
    data class Ready(
        val clip: ClipView, val askFinished: Boolean, val showSlotHint: Boolean, val offline: Boolean,
        val slow: Boolean, val finishSetup: Boolean,
    ) : ClipUiState
}

class ClipViewModel(
    asked: Long,
    private val clips: ClipRepository,
    private val finished: FinishedPrompt,
    private val deleted: DeletedClips,
    private val messages: Messages,
    private val moved: MovedClips,
    network: NetworkMonitor,
    /** The app's own scope: what the owner asked for is done also when the screen is gone. */
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val asking = MutableStateFlow<DeleteQuestion?>(null)
    val question: StateFlow<DeleteQuestion?> = asking.asStateFlow()

    // The share link may turn out to be another clip while this screen is open.
    private val id: StateFlow<Long> = moved.follow(asked).stateIn(viewModelScope, SharingStarted.Eagerly, moved.current(asked))

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ClipUiState> = combine(id.flatMapLatest { clips.clip(it) }, finished.clipToAsk, network.state) { clip, toAsk, net ->
        if (clip == null) {
            ClipUiState.Gone
        } else {
            // showSlotHint, slow and finishSetup belong to downloads and text (phases 6 and 8).
            ClipUiState.Ready(clip, toAsk == clip.row.id, showSlotHint = false, offline = net == NetworkState.OFFLINE, slow = false, finishSetup = false)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClipUiState.Loading)

    suspend fun openOutside(): Intent? = finished.open(id.value)

    fun setStatus(state: WatchState) {
        val event = when (state) {
            WatchState.NOT_WATCHED -> WatchEvent.SET_NOT_WATCHED
            WatchState.WATCHING -> WatchEvent.SET_WATCHING
            WatchState.WATCHED -> WatchEvent.SET_WATCHED
        }
        appScope.launch {
            finished.forget(listOf(id.value))
            clips.watch(listOf(id.value), event)
        }
    }

    fun answerFinished(watched: Boolean) {
        val clip = id.value
        appScope.launch {
            finished.forget(listOf(clip))
            if (!watched) return@launch
            val before = clips.watch(listOf(clip), WatchEvent.FINISHED)
            messages.showUndo(Words.text(R.string.snack_marked_watched)) { clips.restoreWatch(before) }
        }
    }

    /** "Check again" and "Try details again": this clip only, whatever went wrong before. */
    fun tryDetailsAgain() {
        appScope.launch { clips.retryDetails(id.value) }
    }

    /** Asks first when there are files (rule 13). [onGone] leaves the screen. */
    fun delete(onGone: () -> Unit) {
        viewModelScope.launch {
            val clip = clips.clip(id.value).first() ?: return@launch onGone()
            val files = listOfNotNull(clip.video, clip.audio)
            if (files.isEmpty()) deleteNow(onGone) else asking.value = DeleteQuestion(listOf(clip.row.id), files.sumOf { it.sizeBytes }, files.any { it.isProtected })
        }
    }

    fun answerDelete(yes: Boolean, onGone: () -> Unit) {
        asking.value = null
        if (yes) deleteNow(onGone)
    }

    private fun deleteNow(onGone: () -> Unit) {
        val clip = id.value
        appScope.launch {
            finished.forget(listOf(clip))
            deleteWithUndo(listOf(clip), clips, deleted, messages)
        }
        onGone()
    }
}
