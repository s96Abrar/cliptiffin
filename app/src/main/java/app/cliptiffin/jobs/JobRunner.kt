package app.cliptiffin.jobs

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.Settings
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.LONGEST_PAUSE_MS
import app.cliptiffin.data.readSizes
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.EngineUpdater
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.files.FreeSpace
import app.cliptiffin.files.MediaPublisher
import app.cliptiffin.files.NEARLY_FULL_BYTES
import app.cliptiffin.files.WorkDirs
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.link.ParsedLink
import app.cliptiffin.transcript.TranscriptJob
import app.cliptiffin.transcript.TranscriptOutcome
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A job that is over: done when [error] is null. [lower] is set when the site had no picture as good as asked for. */
data class JobEnd(
    val jobId: Long, val clipId: Long, val title: String?, val platform: Platform, val type: JobType, val thenShare: Boolean,
    val error: AppError? = null, val lower: LowerQuality? = null,
)
data class LowerQuality(val asked: VideoQuality, val got: VideoQuality)

/**
 * Does the jobs, one after the other (TRD section 7.3). Only DownloadQueue calls [runEligible], and only while it holds
 * the queue's lock, so there is never a second download.
 *
 * The row in the database decides. Every change here says "only if the job is still RUNNING"; when that changes nothing,
 * the owner cancelled it or deleted its clip, and whatever was made is thrown away.
 *
 * A work folder exists only for a job that waits or runs. All that may block runs on the IO dispatcher.
 */
class JobRunner(
    private val db: ClipTiffinDatabase,
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val moved: MovedClips,
    private val engine: VideoEngine,
    private val resolver: LinkResolver,
    private val updater: EngineUpdater,
    private val publisher: MediaPublisher,
    private val transcripts: TranscriptJob,
    private val workDirs: WorkDirs,
    private val network: NetworkMonitor,
    private val settings: SettingsRepository,
    private val freeSpace: FreeSpace,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    /** Tells the owner. Runs between two jobs, so it must be quick. */
    private val onEnded: suspend (JobEnd) -> Unit,
) : JobCanceller {

    private val jobs = db.jobs()
    private val shown = MutableStateFlow(emptyMap<Long, EngineProgress>())
    private val failures = MutableStateFlow(emptyMap<Long, String>())
    /** Starting a job and removing left-over folders exclude each other. */
    private val folders = Mutex()
    @Volatile private var running: Pair<Long, Job>? = null

    /** The running job, in memory only. At most two changes a second, and never backwards. */
    val progress: StateFlow<Map<Long, EngineProgress>> = shown.asStateFlow()

    /** What "Copy details" copies for a failed job: cleaned words of the engine. Gone when the app is closed. */
    val details: StateFlow<Map<Long, String>> = failures.asStateFlow()

    /** The database already says CANCELLED; this only makes it quicker. */
    override fun cancel(jobId: Long) {
        running?.takeIf { it.first == jobId }?.second?.cancel()
    }

    /** Is there anything to do on the network of this moment? */
    suspend fun hasDue(): Boolean {
        val net = network.state.value
        return net != NetworkState.OFFLINE && jobs.nextDue(clock.now(), net == NetworkState.UNMETERED, settings.settings.first().wifiOnly) != null
    }

    /** Returns when no job may run now, also not after a short pause. */
    suspend fun runEligible() = withContext(dispatchers.io) {
        while (true) {
            val net = network.state.value
            if (net == NetworkState.OFFLINE) break
            val unmetered = net == NetworkState.UNMETERED
            val wifiOnly = settings.settings.first().wifiOnly
            val job = jobs.nextDue(clock.now(), unmetered, wifiOnly)
            if (job != null) {
                runOne(job.id)
                continue
            }
            // Stay for a job that pauses after a failure: Android may not let the app start again from the background.
            val until = jobs.nextLater(clock.now(), unmetered, wifiOnly) ?: break
            withTimeoutOrNull((until - clock.now()).coerceIn(1, LONGEST_PAUSE_MS)) {
                merge(
                    jobs.dueCount(clock.now(), unmetered, wifiOnly).filter { it > 0 },
                    network.state.filter { it != net },
                    settings.settings.filter { it.wifiOnly != wifiOnly },
                ).first()
            }
        }
    }

    /** Removes the folders of jobs that neither wait nor run, such as one that was cancelled while it waited. */
    suspend fun removeLeftovers() = withContext(dispatchers.io) {
        folders.withLock {
            val found = workDirs.jobIds()
            if (found.isNotEmpty()) (found - jobs.activeIds().toSet()).forEach(workDirs::clear)
        }
    }

    private suspend fun runOne(id: Long) {
        val started = folders.withLock { jobs.start(id, clock.now()) == 1 }
        if (!started) return
        shown.update { it + (id to EngineProgress(null, JobStage.FETCHING)) }
        failures.update { it - id }
        var answer: Outcome<*>? = null
        try {
            answer = untilStopped(id)
        } finally {
            withContext(NonCancellable) {
                try {
                    end(id, answer)
                } finally {
                    shown.update { it - id }
                }
            }
        }
    }

    /** Null when the job was stopped: cancelled, no fitting network, or Android stopped the worker. */
    private suspend fun untilStopped(id: Long): Outcome<*>? = coroutineScope {
        val work = async { attempt(id) }
        running = id to work
        val watch = launch {
            combine(jobs.stateOf(id), mayGoOn(id)) { state, fits -> state == JobState.DONE || state == JobState.RUNNING && fits }.first { !it }
            work.cancel()
        }
        val stages = launch {
            // The row says FETCHING already. The first stage seen here can be a later one, and must be written then.
            shown.map { it[id]?.stage }.filterNotNull().onStart { emit(JobStage.FETCHING) }.distinctUntilChanged().drop(1).collect { jobs.setStage(id, it) }
        }
        try {
            work.await()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            running = null
            watch.cancel()
            stages.cancel()
        }
        // The scope ends only when the engine's program has ended too, also one that is slow to stop.
    }

    /** Once everything is here, a lost network does no harm. */
    private suspend fun mayGoOn(id: Long) = jobs.byId(id).let { job ->
        // Whether it needs Wi-Fi can change while it runs: a text without captions sends the sound.
        combine(network.state, settings.settings.map { it.wifiOnly }.distinctUntilChanged(), shown.map { it[id]?.stage }.distinctUntilChanged(), jobs.needsMedia(id).distinctUntilChanged()) { net, wifiOnly, stage, needsMedia ->
            stage == JobStage.FINISHING || job != null && job.copy(needsMedia = needsMedia ?: job.needsMedia).fits(net, wifiOnly)
        }
    }

    /** Null: the job has to wait for another network. */
    private suspend fun attempt(id: Long): Outcome<*>? = try {
        when (val found = resolved(id)) {
            is Outcome.Err -> found
            is Outcome.Ok -> found.value.let { (job, clip) -> if (job.type == JobType.TRANSCRIPT) write(job, clip) else download(job, clip) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        // The text could hold a link or a title. A full phone makes anything throw, and the owner can do something about that.
        failed(if (freeSpace.bytes() < NEARLY_FULL_BYTES) ErrorCode.STORAGE_FULL else ErrorCode.UNKNOWN)
    } catch (_: LinkageError) {
        failed(ErrorCode.UNKNOWN)
    } catch (_: VirtualMachineError) {
        failed(ErrorCode.UNKNOWN)                                       // out of memory: it would only happen again
    }

    /** The words of a clip. [TranscriptJob] stores them and marks the job done in one step. */
    private suspend fun write(job: JobEntity, clip: ClipEntity): Outcome<*>? {
        val folder = folderFor(job.id, null)
        var answer = transcripts.run(job, clip, folder, follow(job.id))
        val code = (answer as? TranscriptOutcome.Failed)?.error?.code
        if (code?.retry == RetryPolicy.UPDATE_ENGINE && jobs.markEngineRetried(job.id) == 1) {
            if (settings.settings.first().engineAutoUpdate) updater.update(force = true)
            answer = transcripts.run(jobs.byId(job.id) ?: job, clip, folder, follow(job.id))
        }
        return when (answer) {
            TranscriptOutcome.Stored -> Outcome.Ok(Unit)
            TranscriptOutcome.NeedsMediaNetwork -> null
            is TranscriptOutcome.Failed -> Outcome.Err(answer.error)
        }
    }

    private suspend fun download(job: JobEntity, clip: ClipEntity): Outcome<*> {
        val id = job.id
        val saved = settings.settings.first()
        val (kind, download) = when (job.type) {
            JobType.VIDEO -> MediaKind.VIDEO to DownloadKind.VIDEO
            JobType.AUDIO -> MediaKind.AUDIO to DownloadKind.AUDIO
            JobType.TRANSCRIPT -> return failed(ErrorCode.UNKNOWN)      // write() does these
        }
        val quality = if (kind == MediaKind.VIDEO) job.quality ?: saved.qualityFor(clip.platform) else null
        val folder = folderFor(id, quality)
        missingSpace(id, clip, quality)?.let { return Outcome.Err(AppError(ErrorCode.STORAGE_FULL, bytesNeeded = it)) }

        val request = DownloadRequest(id, clip.canonicalUrl, clip.platform, download, quality, folder)
        var answer = engine.download(request, follow(id))
        if (answer is Outcome.Err && answer.error.code.retry == RetryPolicy.UPDATE_ENGINE && jobs.markEngineRetried(id) == 1) {
            if (settings.settings.first().engineAutoUpdate) updater.update(force = true)
            answer = engine.download(request, follow(id))
        }
        val files = when (answer) {
            is Outcome.Err -> return answer
            is Outcome.Ok -> answer.value
        }
        shown.update { it + (id to EngineProgress(100, JobStage.FINISHING)) }
        return publisher.publish(id, clip.id, kind, files, saved.showInGallery)
    }

    /** The job and its clip with a real address. The engine never sees an unresolved link. */
    private suspend fun resolved(id: Long): Outcome<Pair<JobEntity, ClipEntity>> {
        val job = jobs.byId(id) ?: return failed(ErrorCode.CANCELLED)
        val clip = db.clips().byId(job.clipId) ?: return failed(ErrorCode.CANCELLED)
        if (!clip.needsResolve) return Outcome.Ok(job to clip)
        val asked = ParsedLink(clip.platform, clip.mediaKey, clip.canonicalUrl, clip.originalUrl, needsResolve = true)
        val link = when (val answer = resolver.resolve(asked)) {
            is Outcome.Err -> return answer
            is Outcome.Ok -> answer.value
        }
        moved.moved(clip.id, clips.applyResolved(clip.id, link))
        // The clip may have become another one that was saved before, and the job may have gone with it.
        val now = jobs.byId(id)?.takeIf { it.state == JobState.RUNNING } ?: return failed(ErrorCode.CANCELLED)
        val real = db.clips().byId(now.clipId)?.takeIf { !it.needsResolve } ?: return failed(ErrorCode.CANCELLED)
        return Outcome.Ok(now to real)
    }

    /** What is there from an earlier try is used again, but only for the same quality (DATA-3). */
    private fun folderFor(id: Long, quality: VideoQuality?): File {
        val wanted = quality?.name ?: "-"
        val note = File(workDirs.dirFor(id), WorkDirs.QUALITY)
        if (!note.exists() || note.readText() != wanted) {
            workDirs.clear(id)
            workDirs.dirFor(id)
            note.writeText(wanted)
        }
        return workDirs.dirFor(id)
    }

    /** The parts and the finished file are there together for a moment, so twice the size. Null when there is room. */
    private fun missingSpace(id: Long, clip: ClipEntity, quality: VideoQuality?): Long? {
        val expected = quality?.let { readSizes(clip.sizesJson)[it] }
        val needed = expected?.let { it * 2 } ?: UNKNOWN_SIZE_BYTES
        return (needed - workDirs.bytesOf(id) - freeSpace.bytes()).takeIf { it > 0 }
    }

    /** Called by the engine on a thread of its own, up to ten times a second. */
    private fun follow(id: Long): (EngineProgress) -> Unit {
        var last = 0L
        return { new ->
            val before = shown.value[id]
            val now = clock.now()
            if (before?.stage != new.stage || now - last !in 0 until PROGRESS_EVERY_MS) {
                last = now
                val percent = listOfNotNull(new.percent, before?.percent).maxOrNull()
                shown.update { it + (id to EngineProgress(percent, new.stage)) }
            }
        }
    }

    /** Runs to its end whatever happens. */
    private suspend fun end(id: Long, answer: Outcome<*>?) {
        val now = clock.now()
        val job = jobs.byId(id)
        when {
            // Asked of the row: the job can be stopped in the moment after it was done.
            job?.state == JobState.DONE -> {
                workDirs.clear(id)
                media.emptyTrash()                                      // the file this one replaced
                tell(job, lower = lowerQuality(job))
            }
            job != null && answer is Outcome.Err -> endFailed(job, answer.error, now)
            else -> if (jobs.requeue(id, now) == 0) workDirs.clear(id)
        }
    }

    private suspend fun endFailed(job: JobEntity, error: AppError, now: Long) {
        val code = error.code
        val kept = when {
            // The engine noticed first that the network is gone. An orderly stop, not a failure.
            code == ErrorCode.OFFLINE && network.state.value == NetworkState.OFFLINE -> jobs.requeue(job.id, now)
            code.retry == RetryPolicy.AUTO && job.attempts < PAUSES_MS.size -> jobs.retryLater(job.id, now + PAUSES_MS[job.attempts], now)
            else -> 0
        }
        if (kept == 1) return
        workDirs.clear(job.id)                                          // first: it may be what fills the phone
        val missing = if (code == ErrorCode.STORAGE_FULL) error.bytesNeeded ?: missingAfter(job) else null
        val retryAt = error.retryAtMs ?: if (code == ErrorCode.BOT_CHECK || code == ErrorCode.RATE_LIMITED) now + HOUR_MS else null
        if (jobs.fail(job.id, code, retryAt, missing, now) == 0) return
        error.detail?.let { words -> failures.update { it + (job.id to words) } }
        // It carries on by itself after an update, so it doesn't need the owner.
        if (code != ErrorCode.EXTRACTOR_OUTDATED) tell(job, error = AppError(code, retryAtMs = retryAt, bytesNeeded = missing))
    }

    private suspend fun missingAfter(job: JobEntity): Long? {
        if (job.type == JobType.TRANSCRIPT) return (TranscriptJob.NEEDED_BYTES - freeSpace.bytes()).takeIf { it > 0 }
        val clip = db.clips().byId(job.clipId) ?: return null
        val quality = if (job.type == JobType.VIDEO) job.quality ?: settings.settings.first().qualityFor(clip.platform) else null
        return missingSpace(job.id, clip, quality)
    }

    private suspend fun lowerQuality(job: JobEntity): LowerQuality? {
        val clip = db.clips().byId(job.clipId) ?: return null
        if (job.type != JobType.VIDEO || clip.platform != Platform.YOUTUBE) return null
        val height = db.media().ofKind(clip.id, MediaKind.VIDEO)?.height ?: return null
        val asked = job.quality ?: settings.settings.first().qualityFor(clip.platform)
        val got = qualityOf(height)
        return if (got > asked) LowerQuality(asked, got) else null      // the best comes first in VideoQuality
    }

    private suspend fun tell(job: JobEntity, error: AppError? = null, lower: LowerQuality? = null) {
        val clip = db.clips().byId(job.clipId)?.takeIf { it.deletedAt == null } ?: return
        // Asked again: "then share" can have been tapped while it was running.
        val thenShare = jobs.byId(job.id)?.thenShare ?: job.thenShare
        try {
            onEnded(JobEnd(job.id, clip.id, clip.title ?: clip.sharedTitle, clip.platform, job.type, thenShare, error, lower))
        } catch (_: Exception) {
            // A message that can't be shown must not hold up the queue.
        }
    }

    private fun failed(code: ErrorCode) = Outcome.Err(AppError(code))

    private companion object {
        const val PROGRESS_EVERY_MS = 500L
        const val HOUR_MS = 3_600_000L
        const val UNKNOWN_SIZE_BYTES = 300_000_000L
        /** After the first, second and third failure in a row. The fourth is the last. */
        val PAUSES_MS = listOf(30_000L, 60_000L, LONGEST_PAUSE_MS)
    }
}

/** May this job run on this network? The same rule as in JobDao.nextDue. */
internal fun JobEntity.fits(network: NetworkState, wifiOnly: Boolean): Boolean = when (network) {
    NetworkState.OFFLINE -> false
    NetworkState.UNMETERED -> true
    NetworkState.METERED -> !wifiOnly || allowMetered || !needsMedia
}

/** The saved quality, or 720p and "Better" while none was chosen. */
fun Settings.qualityFor(platform: Platform): VideoQuality = when (platform) {
    Platform.YOUTUBE -> qualityYouTube ?: VideoQuality.P720
    Platform.FACEBOOK -> qualityFacebook ?: VideoQuality.BEST
}

/** The name of a picture by its shorter side. Sites cut a few lines, so 1080p can be 1036 high. */
internal fun qualityOf(height: Int): VideoQuality = when {
    height >= 900 -> VideoQuality.BEST
    height >= 600 -> VideoQuality.P720
    height >= 420 -> VideoQuality.P480
    else -> VideoQuality.DATA_SAVER
}
