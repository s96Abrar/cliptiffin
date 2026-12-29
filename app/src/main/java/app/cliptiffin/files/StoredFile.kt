package app.cliptiffin.files

import app.cliptiffin.core.WatchState

data class StorageUsage(val videoBytes: Long, val audioBytes: Long, val freeBytes: Long)

data class StoredFile(
    val mediaId: Long, val clipId: Long, val sizeBytes: Long, val isProtected: Boolean, val lastUsedAt: Long,
    val watchState: WatchState, val watchedAt: Long?, val hasActiveJob: Boolean,
)
