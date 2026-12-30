package app.cliptiffin.ui.shareout

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.failures
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.share.LARGE_VIDEO_BYTES
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareOut
import app.cliptiffin.share.ShareTarget
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * S-11. [missing]: [kind] isn't on the phone, so "Get video, then share" takes the place of the apps. [bytes] is the size of
 * the chosen file. [large]: say that WhatsApp may refuse it.
 */
data class ShareUiState(
    val clip: ClipView, val kind: ShareKind, val targets: List<ShareTarget>, val missing: Boolean,
    val bytes: Long? = null, val large: Boolean = false,
)

class ShareViewModel(
    private val asked: Long,
    /** What is chosen first: the link, or the file that was fetched to be shared. */
    first: ShareKind?,
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val jobs: JobRepository,
    private val out: ShareOut,
    private val messages: Messages,
    private val moved: MovedClips,
    dispatchers: AppDispatchers,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val clipId get() = moved.current(asked)
    private val chosen = MutableStateFlow(first ?: ShareKind.LINK)

    /** Null while loading, and when the clip is gone: the sheet then shows nothing. */
    val state: StateFlow<ShareUiState?> = combine(clips.clip(clipId), chosen.map { it to out.targets(it) }.flowOn(dispatchers.io)) { clip, (kind, targets) ->
        clip?.let { stateOf(it, kind, targets) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // A file that was deleted in the gallery must not be offered.
        appScope.launch { media.dropMissing(clipId) }
    }

    fun choose(kind: ShareKind) {
        chosen.value = kind
    }

    /**
     * Hands the chosen thing to [target], or to the phone's own menu. [start] starts an activity and says whether that worked.
     * An app that has gone since the sheet opened: the menu. A file that has gone: a message, and the sheet offers to get it again.
     */
    fun send(target: ShareTarget?, start: (Intent) -> Boolean, onSent: () -> Unit) {
        val kind = chosen.value
        viewModelScope.launch(appScope.failures) {
            val clip = clips.clip(clipId).first() ?: return@launch
            when (val answer = out.intent(clip, kind, target)) {
                is Outcome.Err -> {
                    media.dropMissing(clipId)
                    messages.show(Words.text(if (kind == ShareKind.TEXT) R.string.text_gone else R.string.file_gone))
                }
                is Outcome.Ok -> {
                    val started = start(answer.value) || target != null && (out.intent(clip, kind, null) as? Outcome.Ok)?.let { start(it.value) } == true
                    if (started) onSent()
                }
            }
        }
    }

    /** "Get video, then share", at the quality of Settings. The offer comes as a message or a notification (DownloadNews). */
    fun getThenShare() {
        val type = when (chosen.value) {
            ShareKind.LINK -> return
            ShareKind.VIDEO -> JobType.VIDEO
            ShareKind.AUDIO -> JobType.AUDIO
            ShareKind.TEXT -> JobType.TRANSCRIPT
        }
        val clip = clipId
        appScope.launch { jobs.enqueue(clip, type, thenShare = true) }
    }
}

internal fun stateOf(clip: ClipView, kind: ShareKind, targets: List<ShareTarget>): ShareUiState {
    val file = when (kind) {
        ShareKind.VIDEO -> clip.video
        ShareKind.AUDIO -> clip.audio
        ShareKind.LINK, ShareKind.TEXT -> null
    }
    val missing = when (kind) {
        ShareKind.LINK -> false
        ShareKind.TEXT -> !clip.hasTranscript
        ShareKind.VIDEO, ShareKind.AUDIO -> file == null
    }
    return ShareUiState(
        clip, kind, targets, missing, bytes = file?.sizeBytes,
        large = kind == ShareKind.VIDEO && (file?.sizeBytes ?: 0) > LARGE_VIDEO_BYTES,
    )
}

/** For the sheet that opens after a download. */
fun shareKindOf(type: JobType): ShareKind = when (type) {
    JobType.VIDEO -> ShareKind.VIDEO
    JobType.AUDIO -> ShareKind.AUDIO
    JobType.TRANSCRIPT -> ShareKind.TEXT
}
