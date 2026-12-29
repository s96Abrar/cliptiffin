package app.cliptiffin.data

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState

// Copied from TRD section 5, because the components draw them. Step P3.6 adds ClipView and the mappers.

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
