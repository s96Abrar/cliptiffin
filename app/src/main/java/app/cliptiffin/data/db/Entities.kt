package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState

@Entity(
    tableName = "clip",
    indices = [Index("media_key", unique = true), Index("deleted_at", "watch_state", "saved_at"), Index("meta_state")],
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "media_key") val mediaKey: String,                 // yt:… , fb:… , or fbshare:… until resolved
    val platform: Platform,
    @ColumnInfo(name = "canonical_url") val canonicalUrl: String,         // the only address the engine may receive
    @ColumnInfo(name = "original_url") val originalUrl: String,           // as shared; opens Facebook
    @ColumnInfo(name = "needs_resolve") val needsResolve: Boolean,
    val title: String? = null,                                            // cleaned site title, or the owner's own
    @ColumnInfo(name = "title_edited", defaultValue = "0") val titleEdited: Boolean = false,
    @ColumnInfo(name = "shared_title") val sharedTitle: String? = null,   // words that came with the link; shown until title exists
    val author: String? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    @ColumnInfo(name = "thumb_path") val thumbPath: String? = null,       // relative to filesDir
    @ColumnInfo(name = "thumb_width") val thumbWidth: Int? = null,
    @ColumnInfo(name = "thumb_height") val thumbHeight: Int? = null,
    @ColumnInfo(name = "average_color") val averageColor: Int? = null,    // ARGB, from the thumbnail scaled to 1×1
    @ColumnInfo(name = "sizes_json") val sizesJson: String? = null,       // {"P720":12345678,…}; known sizes only
    @ColumnInfo(name = "meta_state", defaultValue = "PENDING") val metaState: MetaState = MetaState.PENDING,
    @ColumnInfo(name = "meta_error") val metaError: ErrorCode? = null,
    @ColumnInfo(name = "meta_attempts", defaultValue = "0") val metaAttempts: Int = 0,
    @ColumnInfo(name = "meta_checked_at") val metaCheckedAt: Long? = null,
    @ColumnInfo(name = "saved_at") val savedAt: Long,                     // updated when shared again
    @ColumnInfo(name = "watch_state", defaultValue = "NOT_WATCHED") val watchState: WatchState = WatchState.NOT_WATCHED,
    @ColumnInfo(name = "watched_at") val watchedAt: Long? = null,         // set with WATCHED, null otherwise
    @ColumnInfo(name = "last_opened_at") val lastOpenedAt: Long? = null,  // orders the Continue row
    /** Nothing writes this any more: the phone's player plays the files. Kept for the database, export and merging. */
    @ColumnInfo(name = "position_ms", defaultValue = "0") val positionMs: Long = 0,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,         // hidden, Undo still possible
)

@Entity(
    tableName = "media_file",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", "kind", unique = true), Index("deleted_at")],
)
data class MediaFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val kind: MediaKind,
    val uri: String,                                                      // content://… or file:// inside filesDir/media
    @ColumnInfo(name = "in_gallery") val inGallery: Boolean,
    val mime: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    val height: Int? = null,                                              // the shorter side in pixels; null for audio
    @ColumnInfo(name = "is_protected", defaultValue = "0") val isProtected: Boolean = false,  // clean-up skips it
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,         // hidden, Undo still possible
)

@Entity(
    tableName = "job",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", "type", unique = true), Index("state", "created_at")],
)
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val type: JobType,
    val state: JobState,
    val quality: VideoQuality? = null,                                    // VIDEO only
    val stage: JobStage? = null,                                          // RUNNING only
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,                // starts that ended in an AUTO error
    @ColumnInfo(defaultValue = "0") val interruptions: Int = 0,           // times the process died while RUNNING
    @ColumnInfo(name = "engine_retried", defaultValue = "0") val engineRetried: Boolean = false,
    @ColumnInfo(name = "needs_media", defaultValue = "1") val needsMedia: Boolean = true, // false: captions only, any network
    @ColumnInfo(name = "allow_metered", defaultValue = "0") val allowMetered: Boolean = false, // "Use mobile data" for this item
    @ColumnInfo(name = "then_share", defaultValue = "0") val thenShare: Boolean = false, // offer Share when done
    @ColumnInfo(name = "not_before", defaultValue = "0") val notBefore: Long = 0,        // wait after a failure
    @ColumnInfo(name = "retry_at") val retryAt: Long? = null,             // shown as "Try again after …"
    @ColumnInfo(name = "error_code") val errorCode: ErrorCode? = null,
    @ColumnInfo(name = "bytes_needed") val bytesNeeded: Long? = null,     // STORAGE_FULL only
    @ColumnInfo(name = "output_uri") val outputUri: String? = null,       // unfinished output, saved before the first byte
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "transcript",
    foreignKeys = [ForeignKey(ClipEntity::class, ["id"], ["clip_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("clip_id", unique = true)],
)
data class TranscriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    val language: String? = null,
    val source: TranscriptSource,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "transcript_segment",
    foreignKeys = [ForeignKey(TranscriptEntity::class, ["id"], ["transcript_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transcript_id", "idx", unique = true)],
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "transcript_id") val transcriptId: Long,
    val idx: Int,                                                         // 0, 1, 2 …
    @ColumnInfo(name = "start_ms") val startMs: Long,                     // -1 when the time is unknown
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,                                                     // never contains a line break
)

@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = [FTS_TOKENCHARS])
@Entity(tableName = "clip_fts")
data class ClipFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,              // = clip.id
    val title: String,
    val author: String,
    val body: String,                                                     // segment texts in idx order, joined with \n
)

@Entity(tableName = "file_trash")
data class TrashEntity(
    @PrimaryKey val uri: String,                                          // file still to be deleted from the phone
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
