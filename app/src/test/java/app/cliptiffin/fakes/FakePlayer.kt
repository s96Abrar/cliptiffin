package app.cliptiffin.fakes

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** A player without sound and picture. Its time stands still until a test sets [at]. Main thread only, like the real one. */
@OptIn(UnstableApi::class)
class FakePlayer(private val lengthMs: Long = 100_000) : SimpleBasePlayer(Looper.getMainLooper()) {
    var item: MediaItem? = null
        private set
    var released = false
        private set
    var at = 0L
        set(value) { field = value; invalidateState() }
    private var wants = false
    private var speed = PlaybackParameters.DEFAULT
    private var state = STATE_IDLE
    private var error: PlaybackException? = null

    /** Ready and paused, for a screen without a ViewModel. */
    fun showing(at: Long) {
        setMediaItem(MediaItem.fromUri("content://fake/1"), at)
        prepare()
    }

    fun end() { at = lengthMs; state = STATE_ENDED; invalidateState() }

    fun fail() {
        error = PlaybackException("no", null, PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)
        state = STATE_IDLE
        invalidateState()
    }

    override fun getState(): State {
        val item = item
        val list = if (item == null) emptyList() else listOf(MediaItemData.Builder("only").setMediaItem(item).setDurationUs(lengthMs * 1000).setIsSeekable(true).build())
        return State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(list)
            .setPlaybackState(state)
            .setPlayerError(error)
            .setPlayWhenReady(wants, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackParameters(speed)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            // A number, not a clock: the default supplier would go on by itself while it plays.
            .setContentPositionMs(PositionSupplier { at })
            .build()
    }

    private fun done(change: () -> Unit): ListenableFuture<*> { change(); return Futures.immediateVoidFuture() }

    override fun handleSetMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) = done {
        item = mediaItems.single()
        at = if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs
    }
    override fun handlePrepare() = done { state = STATE_READY }
    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done { wants = playWhenReady }
    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters) = done { speed = playbackParameters }
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done { at = positionMs; if (state == STATE_ENDED) state = STATE_READY }
    override fun handleSetVideoOutput(videoOutput: Any) = done { }
    override fun handleClearVideoOutput(videoOutput: Any?) = done { }
    override fun handleRelease() = done { released = true }
}
