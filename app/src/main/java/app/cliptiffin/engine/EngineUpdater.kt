package app.cliptiffin.engine

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.SettingsRepository
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class EngineStatus(val version: String?, val lastCheckedAt: Long?, val lastCheckOk: Boolean, val updating: Boolean)

sealed interface EngineUpdateResult {
    data class Updated(val version: String) : EngineUpdateResult
    data object UpToDate : EngineUpdateResult
    data class Failed(val error: AppError) : EngineUpdateResult         // the engine before it is still in use
}

interface EngineUpdater {
    val status: StateFlow<EngineStatus>
    suspend fun ensureReady(): Outcome<Unit>                            // before every engine call
    suspend fun update(force: Boolean): EngineUpdateResult              // force: "Check now", or a site broke
}

/**
 * Starts the engine for the first time, keeps it new and brings the last working one back (TRD §8.3).
 *
 * The files in `program.folder`:
 * - `yt-dlp`, the engine; `yt-dlp.prev`, the one before it; `yt-dlp.new`, a download that isn't in use yet
 * - `yt-dlp.unverified`, a mark: nobody has seen the engine start yet. It is written before the engine changes and
 *   deleted last, so after a crash at any moment the next start tries the engine and repairs it. In an update it holds the
 *   version that is being replaced, so that the repair never keeps a lower one.
 *
 * [onNewEngine] queues what waited for a new engine. It runs while no engine call can, so it must not call the engine.
 */
class YtDlpUpdater(
    private val program: EngineProgram,
    private val certificates: CaBundle,
    private val releases: EngineReleases,
    private val gate: EngineGate,
    private val settings: SettingsRepository,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    private val beforeChange: () -> Unit = {},                          // tests stop here, as a crash would
    private val onNewEngine: suspend () -> Unit,
) : EngineUpdater {

    private val engine = File(program.folder, "yt-dlp")
    private val previous = File(program.folder, "yt-dlp.prev")
    private val fresh = File(program.folder, "yt-dlp.new")
    private val mark = File(program.folder, "yt-dlp.unverified")

    private val startLock = Mutex()
    private val updateLock = Mutex()
    @Volatile private var isStarted = false
    @Volatile private var notBefore = 0L                                // after a failed check, in memory
    @Volatile private var upToDateAt: Long? = null                      // the last forced "nothing newer", in memory

    private val state = MutableStateFlow(EngineStatus(version = null, lastCheckedAt = null, lastCheckOk = true, updating = false))
    override val status: StateFlow<EngineStatus> = state.asStateFlow()

    override suspend fun ensureReady(): Outcome<Unit> = withContext(dispatchers.io) {
        start()?.let { return@withContext Outcome.Err(it) }
        if (!certificates.install()) return@withContext Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY))
        try {
            checkWhenDue()
        } catch (_: IOException) {
            // Settings can't be read or written. The engine works all the same.
        }
        Outcome.Ok(Unit)
    }

    override suspend fun update(force: Boolean): EngineUpdateResult = withContext(dispatchers.io) {
        start()?.let { return@withContext EngineUpdateResult.Failed(it) }
        updateLock.withLock {
            // Ten downloads that fail together ask once.
            val last = upToDateAt
            if (last != null && clock.now() - last in 0 until SAME_ANSWER_MS) return@withLock EngineUpdateResult.UpToDate
            val current = state.value.version ?: gate.details { printedVersion() }
            check(force, current) { swap -> gate.exclusive(swap) }
        }
    }

    // ---- Starting and repairing ----

    /** Null when the engine is ready. Only the first call of a process does something. */
    private suspend fun start(): AppError? {
        if (isStarted) return null
        return startLock.withLock {
            if (isStarted) return@withLock null
            try {
                gate.exclusive { repair() }.also { if (it == null) isStarted = true }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                notReady(e)
            }
        }
    }

    private suspend fun repair(): AppError? {
        val saved = settings.settings.first()
        state.update { it.copy(lastCheckedAt = saved.engineCheckedAt.takeIf { at -> at > 0 }, lastCheckOk = saved.engineCheckOk) }

        program.folder.mkdirs()
        delete(fresh)
        if (!engine.exists() && previous.exists()) move(previous, engine)
        if (!engine.exists()) create(mark)                              // the library may be stopped while it copies
        program.prepare()
        if (!certificates.install()) return AppError(ErrorCode.ENGINE_NOT_READY)
        if (!mark.exists()) return null

        val replaced = mark.readText()                                  // empty at the first start
        var version = printedVersion()
        // A genuine but older engine under a new name starts too.
        val isOlder = version != null && replaced.isNotEmpty() && ReleaseVerifier.compareVersions(version, replaced) < 0
        if ((version == null || isOlder) && previous.exists()) {
            move(previous, engine)
            version = printedVersion()
        }
        if (version == null) {
            delete(engine)
            program.restoreBundled()
            version = printedVersion()
        }
        if (version == null) {
            // Not even the engine of the app starts, so Python itself must be damaged. It is unpacked again after a restart.
            program.forgetUnpacked()
            return AppError(ErrorCode.ENGINE_NOT_READY)
        }
        state.update { it.copy(version = version) }
        onNewEngine()
        delete(mark)
        return null
    }

    // ---- Updating ----

    private suspend fun checkWhenDue() {
        val saved = settings.settings.first()
        if (!isDue(saved.engineAutoUpdate, saved.engineCheckedAt)) return
        if (saved.engineCheckedAt == 0L) {
            // The engine that came with the app is a year old, so the very first call waits for a new one.
            updateLock.withLock {
                val now = settings.settings.first()
                if (now.engineCheckedAt == 0L && isDue(now.engineAutoUpdate, 0)) {
                    val current = state.value.version ?: gate.details { printedVersion() }
                    check(force = true, current) { swap -> gate.exclusive(swap) }
                }
            }
        } else if (updateLock.tryLock()) {
            try {
                gate.exclusiveOrSkip { check(force = false, state.value.version ?: printedVersion()) { swap -> swap() } }
            } finally {
                updateLock.unlock()
            }
        }
    }

    private fun isDue(allowed: Boolean, checkedAt: Long): Boolean {
        val now = clock.now()
        return allowed && now >= notBefore && now - checkedAt !in 0 until DAY_MS    // a clock set back counts as due
    }

    /** Needs [updateLock]. [exclusively] runs the swap while no engine call can run. Throws only cancellation. */
    private suspend fun check(
        force: Boolean, current: String?, exclusively: suspend (suspend () -> EngineUpdateResult) -> EngineUpdateResult,
    ): EngineUpdateResult {
        state.update { it.copy(version = current, updating = true) }
        try {
            val result = try {
                val version = releases.newest(if (force) 0 else MIN_AGE_MS)
                if (version == null || current != null && ReleaseVerifier.compareVersions(version, current) <= 0) {
                    EngineUpdateResult.UpToDate
                } else {
                    releases.fetch(version, fresh)
                    // Not cancellable: a swap takes about two seconds and shouldn't stop half way without need.
                    exclusively { withContext(NonCancellable) { swap(version) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                failed(e)
            }
            remember(result, force)
            return result
        } finally {
            delete(fresh)
            state.update { it.copy(updating = false) }
        }
    }

    private suspend fun swap(version: String): EngineUpdateResult {
        try {
            create(mark)
            mark.writeText(state.value.version.orEmpty())
            if (engine.exists()) move(engine, previous)
            move(fresh, engine)
            if (printedVersion() != version) {
                // It doesn't start, or it is a genuine but older engine under a new name.
                if (previous.exists()) {
                    move(previous, engine)
                } else {
                    delete(engine)
                    program.restoreBundled()
                }
                delete(mark)
                throw UpdateRefused(ErrorCode.UNKNOWN, isAnswer = true)
            }
            state.update { it.copy(version = version) }
            onNewEngine()
            delete(mark)
            return EngineUpdateResult.Updated(version)
        } catch (e: Exception) {
            if (mark.exists()) isStarted = false                        // the next call repairs it
            throw e
        }
    }

    private suspend fun remember(result: EngineUpdateResult, force: Boolean) {
        val now = clock.now()
        val isAnswer = result !is EngineUpdateResult.Failed || result.error.detail == REFUSED
        val isOk = result !is EngineUpdateResult.Failed
        notBefore = if (isAnswer) 0 else now + RETRY_MS
        // The daily check waits 3 days for a release, so its "nothing newer" says nothing about today's.
        upToDateAt = now.takeIf { force && result == EngineUpdateResult.UpToDate }
        state.update { it.copy(lastCheckedAt = if (isAnswer) now else it.lastCheckedAt, lastCheckOk = isOk) }
        try {
            settings.update { it.copy(engineCheckedAt = if (isAnswer) now else it.engineCheckedAt, engineCheckOk = isOk) }
        } catch (_: IOException) {
            notBefore = now + RETRY_MS
        }
    }

    private fun failed(e: Exception): EngineUpdateResult.Failed = EngineUpdateResult.Failed(
        when {
            e is UpdateRefused -> AppError(e.code, detail = if (e.isAnswer) REFUSED else null)
            isDiskFull(e.message) -> AppError(ErrorCode.STORAGE_FULL)
            e is IOException -> AppError(ErrorCode.OFFLINE)
            else -> AppError(ErrorCode.UNKNOWN)
        },
    )

    private fun notReady(e: Exception) =
        AppError(if (isDiskFull((e as? EngineFailure)?.output ?: e.message)) ErrorCode.STORAGE_FULL else ErrorCode.ENGINE_NOT_READY)

    private fun isDiskFull(text: String?) = YtDlpErrorMapper.map(text.orEmpty()) == ErrorCode.STORAGE_FULL

    /** What the engine says about itself, or null when it doesn't start. */
    private suspend fun printedVersion(): String? = try {
        withTimeoutOrNull(PROBE_MS) { runInterruptible { program.run(YtDlpCommands.version) } }
            ?.trim()?.takeIf(EngineReleases.VERSION::matches)
    } catch (_: EngineFailure) {
        currentCoroutineContext().ensureActive()
        null
    }

    private fun create(file: File) {
        beforeChange()
        file.createNewFile()
    }

    private fun delete(file: File) {
        beforeChange()
        file.delete()
    }

    private fun move(from: File, to: File) {
        beforeChange()
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val MIN_AGE_MS = 3 * DAY_MS
        const val RETRY_MS = HOUR_MS
        const val SAME_ANSWER_MS = 5 * 60_000L
        const val PROBE_MS = 60_000L
        const val REFUSED = "The new engine was refused"
    }
}
