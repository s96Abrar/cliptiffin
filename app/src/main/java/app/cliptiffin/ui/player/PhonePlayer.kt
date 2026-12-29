package app.cliptiffin.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

const val SKIP_MS = 10_000L

/**
 * Android's player for files on this phone. It pauses by itself when another app takes the sound and when the headphones
 * are pulled out. It can't reach the network: whatever isn't a local address fails. Captions inside a file stay off.
 * Make it on the main thread, and release it there.
 */
@OptIn(UnstableApi::class)
fun phonePlayer(context: Context): Player {
    val localOnly = DefaultDataSource.Factory(context, PlaceholderDataSource.FACTORY)
    val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    return ExoPlayer.Builder(context, DefaultMediaSourceFactory(localOnly))
        .setAudioAttributes(sound, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(SKIP_MS)
        .setSeekForwardIncrementMs(SKIP_MS)
        .build()
        .apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
}
