package app.cliptiffin.data

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipWithAll
import app.cliptiffin.data.db.LibraryItem
import app.cliptiffin.data.db.MediaFileEntity


enum class SlotStatus { EMPTY, QUEUED, WORKING, STORED, FAILED }

data class Slot(
    val type: JobType,
    val status: SlotStatus,
    val jobId: Long? = null,
    val error: ErrorCode? = null,
    val sizeBytes: Long? = null,
)

data class ClipRow(
    val id: Long,
    val platform: Platform,
    val title: String?,
    val author: String?,
    val durationMs: Long?,
    val thumbPath: String?,
    val thumbWidth: Int?,
    val thumbHeight: Int?,
    val averageColor: Int?,
    val metaState: MetaState,
    val savedAt: Long,
    val watchState: WatchState,
    val positionMs: Long,
    /** Video, audio, text. */
    val slots: List<Slot>,
)

data class ClipView(
    val row: ClipRow, val canonicalUrl: String, val originalUrl: String, val metaError: ErrorCode?,
    val sizes: Map<VideoQuality, Long>, val video: MediaFileEntity?, val audio: MediaFileEntity?, val hasTranscript: Boolean,
)

/** A stored file always counts as stored, whatever its last job did. */
internal fun slot(type: JobType, stored: Boolean, sizeBytes: Long?, jobId: Long?, state: JobState?, error: ErrorCode?): Slot = when {
    stored -> Slot(type, SlotStatus.STORED, jobId, sizeBytes = sizeBytes)
    state == JobState.QUEUED -> Slot(type, SlotStatus.QUEUED, jobId)
    state == JobState.RUNNING -> Slot(type, SlotStatus.WORKING, jobId)
    state == JobState.FAILED -> Slot(type, SlotStatus.FAILED, jobId, error)
    else -> Slot(type, SlotStatus.EMPTY, jobId)              // DONE without a file, CANCELLED, or no job
}

internal fun LibraryItem.toRow(): ClipRow = ClipRow(
    id = id, platform = platform, title = shownTitle, author = author, durationMs = durationMs, thumbPath = thumbPath,
    thumbWidth = thumbWidth, thumbHeight = thumbHeight, averageColor = averageColor, metaState = metaState,
    savedAt = savedAt, watchState = watchState, positionMs = positionMs,
    slots = listOf(
        slot(JobType.VIDEO, videoBytes != null, videoBytes, videoJob, videoState, videoError),
        slot(JobType.AUDIO, audioBytes != null, audioBytes, audioJob, audioState, audioError),
        slot(JobType.TRANSCRIPT, hasText, null, textJob, textState, textError),
    ),
)

internal fun ClipWithAll.toView(sizes: Map<VideoQuality, Long>): ClipView {
    val live = media.filter { it.deletedAt == null }
    val video = live.firstOrNull { it.kind == MediaKind.VIDEO }
    val audio = live.firstOrNull { it.kind == MediaKind.AUDIO }
    val videoJob = jobs.firstOrNull { it.type == JobType.VIDEO }
    val audioJob = jobs.firstOrNull { it.type == JobType.AUDIO }
    val textJob = jobs.firstOrNull { it.type == JobType.TRANSCRIPT }
    val row = ClipRow(
        id = clip.id, platform = clip.platform, title = clip.title ?: clip.sharedTitle, author = clip.author,
        durationMs = clip.durationMs, thumbPath = clip.thumbPath, thumbWidth = clip.thumbWidth, thumbHeight = clip.thumbHeight,
        averageColor = clip.averageColor, metaState = clip.metaState, savedAt = clip.savedAt, watchState = clip.watchState,
        positionMs = clip.positionMs,
        slots = listOf(
            slot(JobType.VIDEO, video != null, video?.sizeBytes, videoJob?.id, videoJob?.state, videoJob?.errorCode),
            slot(JobType.AUDIO, audio != null, audio?.sizeBytes, audioJob?.id, audioJob?.state, audioJob?.errorCode),
            slot(JobType.TRANSCRIPT, transcript != null, null, textJob?.id, textJob?.state, textJob?.errorCode),
        ),
    )
    return ClipView(
        row = row, canonicalUrl = clip.canonicalUrl, originalUrl = clip.originalUrl, metaError = clip.metaError,
        sizes = sizes, video = video, audio = audio, hasTranscript = transcript != null,
    )
}
