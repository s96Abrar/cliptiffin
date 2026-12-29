package app.cliptiffin.watch

import android.content.Intent
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.share.OpenFile
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import kotlinx.coroutines.flow.first

/** "Play": opens a stored file in the phone's player and keeps the watching status. TRD section 9A.1. */
class PlayFile(
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val jobs: JobRepository,
    private val finished: FinishedPrompt,
    private val files: OpenFile,
    private val messages: Messages,
) {
    /**
     * The video, or else the audio; with [soundOnly] the audio. [start] starts an activity and says whether that worked,
     * so it has to run where activities may be started.
     */
    suspend fun play(clipId: Long, soundOnly: Boolean, start: (Intent) -> Boolean) {
        val clip = clips.clip(clipId).first() ?: return
        val file = if (soundOnly) clip.audio else clip.video ?: clip.audio
        val intent = file?.let { files.intent(it) }
        if (file == null || intent == null) {
            media.dropMissing(clipId)
            val type = if (soundOnly || file?.kind == MediaKind.AUDIO) JobType.AUDIO else JobType.VIDEO
            messages.show(listOf(Words.text(R.string.file_gone)), R.string.file_get_again) { getAgain(clipId, type) }
            return
        }
        finished.opening(clip)
        if (start(intent)) {
            media.touch(file.id)                                        // used just now, for the clean-up
        } else {
            finished.notOpened(clipId)
            messages.show(Words.text(R.string.play_no_app))
        }
    }

    /** The same kind, at the quality of Settings. */
    private suspend fun getAgain(clipId: Long, type: JobType) {
        jobs.enqueue(clipId, type)
        messages.show(Words.counted(if (type == JobType.VIDEO) R.plurals.snack_videos_added else R.plurals.snack_audio_added, 1))
    }
}
