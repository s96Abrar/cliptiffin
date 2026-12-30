package app.cliptiffin.files

import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.WatchState

/**
 * The only code that chooses which stored files are removed without naming them one by one (TRD section 9B). When anything
 * is unclear the file stays: it can be removed tomorrow, but a video that is gone from its site never comes back.
 */
object CleanupPolicy {
    private const val DAY_MS = 24 * 3_600_000L

    /** The rule waits this long after watching, and after the last time the file was played, shared or brought back. */
    const val KEEP_MS = 7 * DAY_MS

    /** The clean-up runs once a day. A phone that was off for a weekend is still believed. */
    private const val BELIEVED_GAP_MS = 3 * DAY_MS

    /**
     * Automatic rule. [enabledAt]: files watched before it are left alone; 0 means no such limit.
     * A time in the future means that the clock was set back since, so nothing is known about its age.
     */
    fun removable(files: List<StoredFile>, rule: CleanupRule, enabledAt: Long, now: Long): List<StoredFile> {
        if (rule == CleanupRule.OFF) return emptyList()
        return removableByHand(files).filter { file ->
            val watchedAt = file.watchedAt ?: return@filter false
            watchedAt in enabledAt..now - KEEP_MS && file.lastUsedAt <= now - KEEP_MS
        }
    }

    /** The button "Remove files from watched clips". */
    fun removableByHand(files: List<StoredFile>): List<StoredFile> =
        files.filter { it.watchState == WatchState.WATCHED && !it.isProtected && !it.hasActiveJob }

    /**
     * False when the phone's clock jumped since the last run on [lastRunAt] (0: there was none), or the phone was off for days.
     * Seven days can seem to be over when somebody sets the date ahead, so such a run removes nothing.
     */
    fun clockIsSteady(lastRunAt: Long, now: Long): Boolean = lastRunAt == 0L || now - lastRunAt in 0..BELIEVED_GAP_MS
}
