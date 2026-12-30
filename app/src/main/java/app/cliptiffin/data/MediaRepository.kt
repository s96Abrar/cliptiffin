package app.cliptiffin.data

import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.core.isNotStored
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.StoredFileItem
import app.cliptiffin.data.db.MAX_IDS
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.files.FreeSpace
import app.cliptiffin.files.MediaTarget
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.files.StoredFile
import java.io.FileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

data class StoredFileRow(
    val mediaId: Long, val clipId: Long, val clipTitle: String?, val platform: Platform, val savedAt: Long, val thumbPath: String?,
    val kind: MediaKind, val sizeBytes: Long, val isProtected: Boolean, val watchState: WatchState,
    /** Something of this clip waits or runs, so "Remove files from watched clips" leaves it alone. */
    val hasActiveJob: Boolean = false,
)

/** What was just hidden, or deleted at once. */
data class Removed(val mediaIds: List<Long>, val bytes: Long, val canUndo: Boolean = true)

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
                watchState = it.watchState, hasActiveJob = it.hasActiveJob,
            )
        }
    }.flowOn(background)

    suspend fun cleanupCandidates(): List<StoredFile> = db.media().storedFilesNow().map { it.candidate() }

    private fun StoredFileItem.candidate() = StoredFile(mediaId, clipId, sizeBytes, isProtected, lastUsedAt, watchState, watchedAt, hasActiveJob)

    /** Counts as using the file: without the mark, the seven days of the clean-up start again. */
    suspend fun setProtected(mediaId: Long, value: Boolean) {
        db.media().setProtected(mediaId, value, clock.now())
    }

    /** Hides the files. Returns their bytes. No file is touched yet, so Undo can bring them back. */
    suspend fun remove(mediaIds: List<Long>): Long = db.withTransaction { hide(mediaIds.distinct(), clock.now()) }

    /**
     * Hides what [choose] takes out of all stored files. It chooses inside the transaction, so a file that was played,
     * protected or asked for in the last moment is seen as it is now.
     */
    suspend fun remove(choose: (List<StoredFile>) -> List<StoredFile>): Removed = db.withTransaction { hideChosen(choose, clock.now()) }

    suspend fun undoRemove(mediaIds: List<Long>) {
        db.withTransaction {
            for (chunk in mediaIds.distinct().chunked(MAX_IDS)) db.media().unhide(chunk, clock.now())
        }
    }

    /**
     * Deletes the files nobody can bring back with Undo any more. A file that can't be deleted comes back: the owner asked for
     * space and didn't get it, and must see that. Returns those. Can be stopped anywhere; the next call goes on.
     */
    suspend fun purgeRemoved(now: Long, undoMs: Long = UNDO_MS): List<Long> = deleteHidden(db.media().hiddenBefore(now - undoMs, now))

    /**
     * For the daily clean-up: without Undo, and only the files [choose] takes. Returns those that couldn't be deleted.
     * Each file is asked about again when its turn comes: what was marked "Not watched", played or queued while the files
     * before it were deleted comes back.
     */
    suspend fun removeForGood(choose: (List<StoredFile>) -> List<StoredFile>): List<Long> {
        val hidden = try {
            db.withTransaction { hideChosen(choose, AT_ONCE) }
        } catch (e: SQLiteException) {
            if (!e.isNotStored) throw e
            return removeAtOnce(choose(cleanupCandidates()).map { it.mediaId }) { id -> choose(cleanupCandidates().filter { it.mediaId == id }).isNotEmpty() }
        }
        return deleteHidden(hidden.mediaIds) { id -> choose(db.media().fileNow(id).map { it.candidate() }).isNotEmpty() }
    }

    /**
     * For a phone so full that not even [remove] can be stored: the file goes first, which makes the room to forget its row.
     * There is no Undo. Returns those that couldn't be deleted. [stillWanted] is asked before each file.
     */
    suspend fun removeAtOnce(mediaIds: List<Long>, stillWanted: suspend (Long) -> Boolean = { true }): List<Long> = mediaIds.distinct().filterNot { id ->
        val uri = db.media().uriOf(id)?.takeIf { stillWanted(id) } ?: return@filterNot true
        deleteFile(uri).also { if (it) db.media().deleteNow(id) }
    }

    /**
     * For "Delete everything": every file on the phone that is the app's, hidden, unfinished and forgotten ones too. Returns
     * what is still there. Nobody may write files meanwhile. Stopped half-way, the library has what is left and nothing else.
     */
    suspend fun deleteAll(): List<String> {
        val left = linkedSetOf<String>()
        for (id in db.media().allIds()) {
            val uri = db.media().uriOf(id) ?: continue
            if (deleteFile(uri)) {
                db.media().deleteNow(id)
            } else {
                left += uri
                db.media().giveBack(id)
            }
        }
        left += emptyTrash()
        for (target in listOf(gallery, privateFiles)) {
            val rest = try {
                target.allUris() + target.pendingUris()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                emptyList()                                             // the gallery doesn't answer: its known files are above
            }
            left += rest.distinct().filterNot { it in left || deleteFile(it) }
        }
        return left.toList()
    }

    private suspend fun hideChosen(choose: (List<StoredFile>) -> List<StoredFile>, at: Long): Removed {
        val ids = choose(cleanupCandidates()).map { it.mediaId }
        return Removed(ids, hide(ids, at))
    }

    private suspend fun hide(mediaIds: List<Long>, at: Long): Long = mediaIds.chunked(MAX_IDS).sumOf { chunk ->
        db.media().bytesOf(chunk).also { db.media().hide(chunk, at) }
    }

    /** The file goes first and then its row, so the row can come back when the file stays. */
    private suspend fun deleteHidden(mediaIds: List<Long>, stillWanted: suspend (Long) -> Boolean = { true }): List<Long> = mediaIds.filter { id ->
        val uri = db.media().uriOfHidden(id) ?: return@filter false     // brought back or replaced since
        if (!stillWanted(id)) {
            db.media().giveBack(id)
            return@filter false
        }
        val gone = deleteFile(uri)
        if (gone) db.media().deleteNow(id) else db.media().giveBack(id)
        !gone
    }

    /** True also when it is gone already. */
    private suspend fun deleteFile(uri: String): Boolean = try {
        targetOf(uri).delete(uri)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        false                                                           // one file must not stop the others
    }

    /** Deletes the files in the trash. Returns the ones that could not be deleted; they stay in the trash. */
    suspend fun emptyTrash(): List<String> {
        val stuck = mutableListOf<String>()
        for (uri in db.trash().all()) {
            if (deleteFile(uri)) db.trash().remove(uri) else stuck += uri
        }
        return stuck
    }

    /** A full phone must not keep a file from being played or shared, so then it isn't noted. */
    suspend fun touch(mediaId: Long) {
        try {
            db.media().touch(mediaId, clock.now())
        } catch (e: SQLiteException) {
            if (!e.isNotStored) throw e
        }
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

    private companion object {
        /** Older than any Undo, so a clean-up that was cut off is finished by the next [purgeRemoved]. */
        const val AT_ONCE = 0L
    }
}
