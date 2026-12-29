package app.cliptiffin.data

import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TrashEntity

/**
 * Puts a finished file in the place of an earlier one of the same kind (DATA-2). Call it inside a transaction.
 * The unique index also counts a hidden row, so that one goes too. The protection stays.
 */
internal suspend fun ClipTiffinDatabase.replaceMedia(file: MediaFileEntity): Long {
    val old = media().ofKind(file.clipId, file.kind) ?: return media().insert(file)
    if (old.uri != file.uri) trash().add(listOf(TrashEntity(old.uri, file.createdAt)))
    media().deleteNow(old.id)
    return media().insert(file.copy(isProtected = file.isProtected || old.isProtected))
}
