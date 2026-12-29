package app.cliptiffin.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.STARTED_AFTER_MS
import app.cliptiffin.watch.WatchEvent
import app.cliptiffin.watch.isPastNinety
import app.cliptiffin.watch.placeToKeep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** S-07. The player itself is in [PlayerViewModel.player]: it comes and goes with the screen, the state stays. */
sealed interface PlayerUiState {
    data object Loading : PlayerUiState
    /** The clip was deleted meanwhile: leave the screen. */
    data object Gone : PlayerUiState
    /** The file was deleted, in the gallery for example. */
    data class FileGone(val row: ClipRow) : PlayerUiState
    /** The file is there, but damaged. */
    data class CantPlay(val row: ClipRow) : PlayerUiState
    data class Ready(val row: ClipRow, val isVideo: Boolean, val hasTranscript: Boolean) : PlayerUiState
}

/**
 * Plays the copy on this phone. [start] when the screen can be seen, [stop] when it can't: only between the two there is a
 * player. Turning the phone calls neither, so the sound doesn't even stop. TRD section 9A.1.
 */
class PlayerViewModel(
    private val asked: Long,
    /** Where to begin, from a line of the text. Null: where the owner stopped. */
    private val atMs: Long?,
    /** The sound, although there may be a video too. */
    private val soundOnly: Boolean,
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val jobs: JobRepository,
    private val finished: FinishedPrompt,
    private val messages: Messages,
    private val moved: MovedClips,
    private val saved: SavedStateHandle,
    private val newPlayer: () -> Player,
    private val appScope: CoroutineScope,
    /** Waits [TICK_MS]. A test lets the time pass itself. */
    private val tick: suspend () -> Unit = { delay(TICK_MS) },
) : ViewModel() {
    private val shown = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val state: StateFlow<PlayerUiState> = shown.asStateFlow()

    private val current = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = current.asStateFlow()

    private var work: Job? = null
    private var file: MediaFileEntity? = null

    // Kept while there is no player.
    private var place: Long? = null
    private var speed = 1f

    private var playedMs = 0L
    private var sinceSavedMs = 0L
    private var sinceTouchedMs = 0L
    /** The owner moved the place, and nothing was seen playing since. */
    private var jumped = false
    /** What the clip was before it became Watched here. */
    private var before: Deferred<Map<Long, WatchState>>? = null

    private val clipId get() = moved.current(asked)

    /** The screen can be seen. The first time it plays at once; whoever comes back finds it paused at the same place. */
    fun start() {
        if (current.value != null || work?.isActive == true) return
        if (shown.value !is PlayerUiState.Loading && shown.value !is PlayerUiState.Ready) return
        work = viewModelScope.launch {
            if (!open()) return@launch
            while (true) {
                tick()
                onTick()
            }
        }
    }

    /** The screen is covered or gone. Nothing plays without it. */
    fun stop() {
        work?.cancel()
        val player = current.value ?: return
        place = keep(player)
        speed = player.playbackParameters.speed
        close()
    }

    fun setSpeed(value: Float) {
        current.value?.setPlaybackSpeed(value)
    }

    /** "Get it again": the same kind, at the quality of Settings. A damaged file is replaced when the new one is here. */
    fun getAgain() {
        val clip = clipId
        val type = if (soundOnly || file?.kind == MediaKind.AUDIO) JobType.AUDIO else JobType.VIDEO
        appScope.launch {
            jobs.enqueue(clip, type)
            messages.show(Words.counted(if (type == JobType.VIDEO) R.plurals.snack_videos_added else R.plurals.snack_audio_added, 1))
        }
    }

    private suspend fun open(): Boolean {
        val clip = clips.clip(clipId).first() ?: return end(PlayerUiState.Gone)
        val found = (if (soundOnly) clip.audio else clip.video ?: clip.audio) ?: return end(PlayerUiState.FileGone(clip.row))
        file = found
        if (!media.isThere(found)) {
            media.dropMissing(clip.row.id)
            return end(PlayerUiState.FileGone(clip.row))
        }
        // After Android stopped the app, the place in the database is newer than the line that was tapped.
        val again = place != null || saved.get<Boolean>(OPENED) == true
        val from = place ?: atMs?.takeUnless { again } ?: clip.row.positionMs
        saved[OPENED] = true
        val player = newPlayer()
        current.value = player
        player.addListener(Listener())
        player.setMediaItem(MediaItem.fromUri(found.uri), from)
        player.setPlaybackSpeed(speed)
        player.playWhenReady = !again
        player.prepare()
        shown.value = PlayerUiState.Ready(clip.row, found.kind == MediaKind.VIDEO, clip.hasTranscript)
        touch()
        return true
    }

    private fun end(state: PlayerUiState): Boolean {
        shown.value = state
        return false
    }

    private fun onTick() {
        val player = current.value?.takeIf { it.isPlaying } ?: return
        jumped = false
        playedMs += TICK_MS
        if (playedMs == STARTED_AFTER_MS) {
            val clip = clipId
            appScope.launch { clips.watch(listOf(clip), WatchEvent.OPENED_IN_APP) }
        }
        if (before == null && isPastNinety(player.currentPosition, player.duration)) markWatched()
        sinceSavedMs += TICK_MS
        if (sinceSavedMs >= SAVE_EVERY_MS) keep(player)
        sinceTouchedMs += TICK_MS
        if (sinceTouchedMs >= TOUCH_EVERY_MS) touch()
    }

    private fun markWatched() {
        val clip = listOf(clipId)
        before = appScope.async {
            finished.forget(clip)                                       // no question about something that is answered
            clips.watch(clip, WatchEvent.FINISHED)
        }
    }

    /** The place, in the database. At most five seconds are lost when Android kills the app. */
    private fun keep(player: Player): Long {
        sinceSavedMs = 0
        val clip = clipId
        val place = if (player.playbackState == Player.STATE_ENDED) 0 else placeToKeep(player.currentPosition, player.duration)
        appScope.launch { clips.setPosition(clip, place) }
        return place
    }

    /** Used just now, so the clean-up leaves it alone (TRD section 9B). */
    private fun touch() {
        sinceTouchedMs = 0
        val id = file?.id ?: return
        appScope.launch { media.touch(id) }
    }

    private fun close() {
        val player = current.value ?: return
        current.value = null                                            // first: its last events are of no use to anybody
        player.release()
    }

    private inner class Listener : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) jumped = true
        }

        /** The last tenth of a reel can be over between two ticks. Who only drags to the end hasn't watched it. */
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && !jumped && before == null) markWatched()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) current.value?.takeIf { it.playerError == null }?.let(::keep)
        }

        override fun onPlayerError(error: PlaybackException) {
            val row = (shown.value as? PlayerUiState.Ready)?.row ?: return
            val broken = file ?: return
            work?.cancel()
            viewModelScope.launch {
                close()
                shown.value = if (media.isThere(broken)) {
                    PlayerUiState.CantPlay(row)
                } else {
                    media.dropMissing(row.id)
                    PlayerUiState.FileGone(row)
                }
            }
        }
    }

    override fun onCleared() {
        stop()
        val was = before ?: return
        appScope.launch {
            val changed = was.await().filterValues { it != WatchState.WATCHED }
            if (changed.isNotEmpty()) messages.showUndo(Words.text(R.string.snack_marked_watched)) { clips.restoreWatch(changed) }
        }
    }

    companion object {
        const val TICK_MS = 500L
        private const val SAVE_EVERY_MS = 5_000L
        private const val TOUCH_EVERY_MS = 600_000L
        private const val OPENED = "opened"
    }
}
