package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.MAX_IDS
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.files.FreeSpace
import app.cliptiffin.files.MediaTarget
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.files.StoredFile
import java.io.FileDescriptor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class StoredFileRow(
    val mediaId: Long, val clipId: Long, val clipTitle: String?, val platform: Platform, val savedAt: Long, val thumbPath: String?,
    val kind: MediaKind, val sizeBytes: Long, val isProtected: Boolean, val watchState: WatchState,
)

/** Stored files, their sizes, Undo and the trash. Only a file is ever removed here; never a link, picture or status. */
class MediaRepository(
    private val db: ClipTiffinDatabase,
    private val gallery: MediaTarget,
    private val privateFiles: MediaTarget,
    private val freeSpace: FreeSpace,
    private val clock: Clock,
) {
    private val background = db.queryExecutor.asCoroutineDispatcher()

    fun usage(): Flow<StorageUsage> = db.media().bytesByKind().distinctUntilChanged().map { rows ->
        fun bytes(kind: MediaKind) = rows.firstOrNull { it.kind == kind }?.bytes ?: 0L
        StorageUsage(videoBytes = bytes(MediaKind.VIDEO), audioBytes = bytes(MediaKind.AUDIO), freeBytes = freeSpace.bytes())
    }.flowOn(background)

    fun files(): Flow<List<StoredFileRow>> = db.media().storedFiles().distinctUntilChanged().map { items ->
        items.map {
            StoredFileRow(
                mediaId = it.mediaId, clipId = it.clipId, clipTitle = it.clipTitle, platform = it.platform, savedAt = it.savedAt,
                thumbPath = it.thumbPath, kind = it.kind, sizeBytes = it.sizeBytes, isProtected = it.isProtected,
                watchState = it.watchState,
            )
        }
    }.flowOn(background)

    suspend fun cleanupCandidates(): List<StoredFile> = db.media().storedFilesNow().map {
        StoredFile(it.mediaId, it.clipId, it.sizeBytes, it.isProtected, it.lastUsedAt, it.watchState, it.watchedAt, it.hasActiveJob)
    }

    suspend fun setProtected(mediaId: Long, value: Boolean) {
        db.media().setProtected(mediaId, value)
    }

    /** Hides the files. Returns their bytes. No file is touched yet, so Undo can bring them back. */
    suspend fun remove(mediaIds: List<Long>): Long = db.withTransaction {
        val now = clock.now()
        var bytes = 0L
        for (chunk in mediaIds.distinct().chunked(MAX_IDS)) {
            bytes += db.media().bytesOf(chunk)
            db.media().hide(chunk, now)
        }
        bytes
    }

    suspend fun undoRemove(mediaIds: List<Long>) {
        db.withTransaction {
            for (chunk in mediaIds.distinct().chunked(MAX_IDS)) db.media().unhide(chunk)
        }
    }

    suspend fun purgeRemoved(now: Long) {
        db.withTransaction {
            db.trash().addRemovedFiles(now - UNDO_MS, now)
            db.media().purge(now - UNDO_MS)
        }
    }

    /** Deletes the files in the trash. Returns the ones that could not be deleted; they stay in the trash. */
    suspend fun emptyTrash(): List<String> {
        val stuck = mutableListOf<String>()
        for (uri in db.trash().all()) {
            if (targetOf(uri).delete(uri)) db.trash().remove(uri) else stuck += uri
        }
        return stuck
    }

    suspend fun touch(mediaId: Long) {
        db.media().touch(mediaId, clock.now())
    }

    /** Asks the phone, not the database. */
    suspend fun isThere(file: MediaFileEntity): Boolean = targetOf(file.uri).exists(file.uri)

    /** Reads a stored file. Null when it is gone. */
    suspend fun <T> read(file: MediaFileEntity, block: suspend (FileDescriptor) -> T): T? = targetOf(file.uri).read(file.uri, block)

    /** The file was deleted in the gallery or by hand: forget its row. */
    suspend fun dropMissing(clipId: Long) {
        for (file in db.media().allOfClip(clipId)) {
            if (file.deletedAt == null && !targetOf(file.uri).exists(file.uri)) db.media().deleteNow(file.id)
        }
    }

    private fun targetOf(uri: String): MediaTarget = if (uri.startsWith("content:")) gallery else privateFiles
}
