package app.cliptiffin.testing

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.fakes.FakeCipher
import app.cliptiffin.fakes.FakeEngineUpdater
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaJoiner
import app.cliptiffin.fakes.FakeMediaTarget
import app.cliptiffin.fakes.FakeNetwork
import app.cliptiffin.fakes.FakeTranscriptService
import app.cliptiffin.fakes.FakeVideoEngine
import app.cliptiffin.fakes.RecordingQueueScheduler
import app.cliptiffin.fakes.RecordingScheduler
import app.cliptiffin.files.MediaPublisher
import app.cliptiffin.files.MediaTarget
import app.cliptiffin.files.StartupRecovery
import app.cliptiffin.files.WorkDirs
import app.cliptiffin.jobs.EnqueueResult
import app.cliptiffin.jobs.JobCanceller
import app.cliptiffin.jobs.JobEnd
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.JobRunner
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.transcript.TranscriptJob
import java.io.File
import java.io.FileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** The time of the test itself, so a pause of two minutes is over at once and still counts as two minutes. */
@OptIn(ExperimentalCoroutinesApi::class)
class VirtualClock(private val test: TestScope) : Clock {
    var ahead = 1_767_225_600_000
    /** For screens with a clock of their own, whose waiting lets the time of the test run on for days. */
    var isStopped = false
    override fun now(): Long = if (isStopped) ahead else ahead + test.testScheduler.currentTime
}

/** The gallery, with a place where the app "is killed": the call never comes back, and nothing after it happens. */
class KillingTarget(private val real: FakeMediaTarget) : MediaTarget by real {
    var killAt: String? = null
    @Volatile var hits = 0
    var onStep: suspend (String) -> Unit = {}

    private suspend fun step(name: String) {
        onStep(name)
        if (name != killAt) return
        hits++
        withContext(NonCancellable) { awaitCancellation() }             // not even a cancellation gets through
    }

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String {
        step("before create")
        return real.createPending(kind, fileName, mime).also { step("after create") }
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T {
        step("before write")
        return real.write(uri, block).also { step("after write") }
    }

    override suspend fun finish(uri: String): Long {
        step("before finish")
        return real.finish(uri).also { step("after finish") }
    }

    override suspend fun delete(uri: String): Boolean {
        step("before delete")
        return real.delete(uri)
    }
}

/** The real queue over a real database, with a fake engine, joiner, network and gallery. */
@OptIn(ExperimentalCoroutinesApi::class)
class QueueRig(test: TestScope) {
    val context: Context = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher(test.testScheduler)
    val dispatchers = AppDispatchers(dispatcher, dispatcher, dispatcher)
    val clock = VirtualClock(test)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    /** For what a kill leaves hanging. */
    val processScope = CoroutineScope(SupervisorJob() + dispatcher)

    val db = ClipTiffinDatabase.open(context, "queue.db")
    val network = FakeNetwork()
    val engine = FakeVideoEngine()
    val updater = FakeEngineUpdater()
    val joiner = FakeMediaJoiner()
    val store = FakeMediaTarget()
    val gallery = KillingTarget(store)
    val space = FakeFreeSpace()
    val workDirs = WorkDirs(File(context.cacheDir, "work"))
    val clips = ClipRepository(db, RecordingScheduler(), clock)
    private val privateStore = FakeMediaTarget()
    val media = MediaRepository(db, gallery, privateStore, space, clock)
    val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = scope) { File(context.filesDir, "queue.preferences_pb") })
    val ended = mutableListOf<JobEnd>()
    val transcripts = TranscriptRepository(db, clock)
    val service = FakeTranscriptService()
    val cipher = FakeCipher()
    val keys = ServiceKeyStore(PreferenceDataStoreFactory.create(scope = scope) { File(context.filesDir, "queue_key.preferences_pb") }, cipher, dispatchers)
    var phoneLanguages = listOf("en")

    /** A new process has a new one. */
    fun newRunner() = JobRunner(
        db, clips, media, MovedClips(), engine, LinkResolver(OkHttpClient.Builder().addInterceptor { error("no network in this test") }.build(), dispatchers), updater,
        MediaPublisher(db, joiner, gallery, privateStore, space, clock),
        TranscriptJob(db, engine, service, joiner, media, transcripts, settings, keys, network, space, dispatchers, clock) { phoneLanguages }, workDirs, network, settings, space, dispatchers, clock,
    ) { ended += it }
    var runner = newRunner()
    val scheduler = RecordingQueueScheduler()
    val jobs = JobRepository(db, scheduler, JobCanceller { runner.cancel(it) }, clock)

    fun recovery(undoMs: Long = UNDO_MS) = StartupRecovery(db, clips, media, workDirs, gallery, privateStore, context.filesDir, context.cacheDir, dispatchers, clock) { undoMs }

    /** [n]: 1 to 9. */
    suspend fun clip(n: Int, platform: Platform = Platform.YOUTUBE, share: Boolean = false, sizesJson: String? = null): Long {
        val address = if (platform == Platform.YOUTUBE) "https://www.youtube.com/watch?v=aaaaaaaaaa$n" else "https://www.facebook.com/reel/10000$n"
        val key = if (share) "fbshare:abc$n" else if (platform == Platform.YOUTUBE) "yt:aaaaaaaaaa$n" else "fb:10000$n"
        val clip = ClipEntity(
            mediaKey = key, platform = platform, canonicalUrl = if (share) "https://www.facebook.com/share/r/abc$n/" else address,
            originalUrl = address, needsResolve = share, title = "Clip $n", savedAt = clock.now(), sizesJson = sizesJson,
        )
        return db.clips().insert(clip).also { db.clips().insertSearchRow(ClipFtsEntity(it, "Clip $n", "", "")) }
    }

    /** Jobs are taken in the order of their creation, so each is a millisecond later. */
    suspend fun job(clipId: Long, type: JobType = JobType.VIDEO, quality: VideoQuality? = VideoQuality.P720): Long {
        clock.ahead++
        return (jobs.enqueue(clipId, type, quality) as EnqueueResult.Added).jobId
    }

    suspend fun row(jobId: Long): JobEntity? = db.jobs().byId(jobId)

    fun folder(jobId: Long) = File(context.cacheDir, "work/$jobId")

    /** What yt-dlp leaves behind. */
    fun fetched(request: DownloadRequest): Outcome<DownloadedMedia> {
        val video = File(request.workDir, "media.136.mp4").apply { writeText("picture") }
        val sound = File(request.workDir, "media.140.m4a").apply { writeText("sound") }
        return Outcome.Ok(DownloadedMedia(video, sound))
    }

    /** Real time, for what happens on the database's own threads. */
    suspend fun reallyWait(ms: Long) = withContext(db.queryExecutor.asCoroutineDispatcher()) { delay(ms) }

    suspend fun until(what: String, check: suspend () -> Boolean) {
        repeat(500) { if (check()) return else reallyWait(10) }
        error("Never: $what")
    }

    /** As in [Rig.close], but without the "process": what [KillingTarget] killed never ends. */
    suspend fun close() = withContext(NonCancellable) {
        processScope.cancel()
        scope.cancel()
        scope.coroutineContext.job.join()
        db.close()
    }
}

/** The engine works unless a test says otherwise. */
fun queueTest(test: suspend TestScope.(QueueRig) -> Unit) = runTest {
    val rig = QueueRig(this)
    rig.engine.onDownload = { request, _ -> rig.fetched(request) }
    try {
        test(rig)
    } finally {
        rig.close()
    }
}
