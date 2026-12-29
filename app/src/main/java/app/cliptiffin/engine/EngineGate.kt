package app.cliptiffin.engine

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * At most two engine programs run: one for details or captions, one for a download. None runs during an update.
 * The locks can't be taken twice: never call one of these functions inside another.
 */
class EngineGate {
    private val details = Mutex()
    private val download = Mutex()

    suspend fun <T> details(block: suspend () -> T): T = details.withLock { block() }

    suspend fun <T> download(block: suspend () -> T): T = download.withLock { block() }

    /** Waits for the download first: it can take an hour, and details go on meanwhile. */
    suspend fun <T> exclusive(block: suspend () -> T): T = download.withLock { details.withLock { block() } }

    /** Null when either is busy. */
    suspend fun <T> exclusiveOrSkip(block: suspend () -> T): T? {
        if (!download.tryLock()) return null
        try {
            if (!details.tryLock()) return null
            try {
                return block()
            } finally {
                details.unlock()
            }
        } finally {
            download.unlock()
        }
    }
}
