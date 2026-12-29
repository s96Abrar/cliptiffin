package app.cliptiffin

import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkManager
import app.cliptiffin.core.AndroidNetworkMonitor
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.SystemClock
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.LibraryTransfer
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.settingsStore
import app.cliptiffin.engine.AssetCaBundle
import app.cliptiffin.engine.EngineGate
import app.cliptiffin.engine.EngineReleases
import app.cliptiffin.engine.EngineUpdater
import app.cliptiffin.engine.LibraryProgram
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.engine.YtDlpEngine
import app.cliptiffin.engine.YtDlpUpdater
import app.cliptiffin.files.GalleryTarget
import app.cliptiffin.files.PhoneFreeSpace
import app.cliptiffin.files.PrivateTarget
import app.cliptiffin.files.Thumbnails
import app.cliptiffin.jobs.DetailsRunner
import app.cliptiffin.jobs.JobCanceller
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.QueueScheduler
import app.cliptiffin.jobs.WorkDetailsScheduler
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.link.OEmbedClient
import app.cliptiffin.share.OpenOutside
import app.cliptiffin.ui.clip.ClipViewModel
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.library.LibraryViewModel
import app.cliptiffin.ui.save.SaveViewModel
import app.cliptiffin.ui.settings.SettingsViewModel
import app.cliptiffin.watch.FinishedPrompt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.plus
import okhttp3.OkHttpClient

/** Builds the objects the app shares. Workers and screens get them from ClipTiffinApp.container. */
class AppContainer(private val context: Context) {

    val dispatchers = AppDispatchers(main = Dispatchers.Main, io = Dispatchers.IO, default = Dispatchers.Default)

    val clock: Clock = SystemClock

    val network: NetworkMonitor by lazy {
        AndroidNetworkMonitor(context.getSystemService(ConnectivityManager::class.java))
    }

    val database: ClipTiffinDatabase by lazy { ClipTiffinDatabase.open(context) }

    private val http: OkHttpClient by lazy { OkHttpClient() }

    val resolver: LinkResolver by lazy { LinkResolver(http, dispatchers) }

    val gallery: GalleryTarget by lazy { GalleryTarget(context, dispatchers) }

    val privateFiles: PrivateTarget by lazy { PrivateTarget(context, dispatchers) }

    val freeSpace: PhoneFreeSpace by lazy { PhoneFreeSpace(context) }

    private val settingsScope = CoroutineScope(SupervisorJob() + dispatchers.io)

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(settingsStore(context, settingsScope))
    }

    // Phase 6 (downloads) replaces these two. Until then they do nothing.
    private val queueScheduler = object : QueueScheduler {
        override suspend fun schedule() = Unit
    }
    private val jobCanceller = JobCanceller { }

    val clipRepository: ClipRepository by lazy { ClipRepository(database, workDetails, clock) }

    val mediaRepository: MediaRepository by lazy {
        MediaRepository(database, gallery, privateFiles, freeSpace, clock)
    }

    val jobRepository: JobRepository by lazy { JobRepository(database, queueScheduler, jobCanceller, clock) }

    val transcriptRepository: TranscriptRepository by lazy { TranscriptRepository(database, clock) }

    val searchRepository: SearchRepository by lazy { SearchRepository(database) }

    // --- Phase 4 ---

    /** For work that has to be finished although its screen is gone, such as saving a link. */
    val appScope = CoroutineScope(SupervisorJob() + dispatchers.default)

    val workDetails: WorkDetailsScheduler by lazy { WorkDetailsScheduler({ WorkManager.getInstance(context) }, appScope) }
    val movedClips = MovedClips()

    val detailsRunner: DetailsRunner by lazy {
        DetailsRunner(clipRepository, database.clips(), resolver, OEmbedClient(http, dispatchers), Thumbnails(context, http, dispatchers), movedClips, engine)
    }

    val openOutside: OpenOutside by lazy { OpenOutside(context) }
    val finishedPrompt: FinishedPrompt by lazy { FinishedPrompt(clipRepository, settingsRepository, openOutside, clock) }
    val messages: Messages by lazy { Messages(clock, appScope + dispatchers.main, Messages.recommendedBy(context)) }
    val deletedClips: DeletedClips by lazy { DeletedClips(clipRepository, mediaRepository, clock, appScope) }
    val transfer: LibraryTransfer by lazy { LibraryTransfer(database, workDetails, clock, dispatchers) }

    fun saveViewModel(saved: SavedStateHandle) = SaveViewModel(clipRepository, settingsRepository, network, finishedPrompt, movedClips, appScope, saved)
    fun libraryViewModel(saved: SavedStateHandle) = LibraryViewModel(clipRepository, jobRepository, finishedPrompt, deletedClips, messages, network, workDetails, appScope, saved)
    fun clipViewModel(clipId: Long) = ClipViewModel(clipId, clipRepository, finishedPrompt, deletedClips, messages, movedClips, network, appScope)
    fun settingsViewModel() = SettingsViewModel(transfer, context.contentResolver, messages, clock, dispatchers, appScope)

    // --- Engine. Nothing here runs before the first engine call: opening the app must not touch it. ---

    private val engineGate = EngineGate()
    private val engineProgram by lazy { LibraryProgram(context) }

    val engineUpdater: EngineUpdater by lazy {
        YtDlpUpdater(
            program = engineProgram,
            certificates = AssetCaBundle(engineProgram.certificates) { context.assets.open("cacert.pem") },
            releases = EngineReleases(http, clock),
            gate = engineGate,
            settings = settingsRepository,
            dispatchers = dispatchers,
            clock = clock,
            // Runs while the engine is locked, so only ever queue work here.
            onNewEngine = {
                jobRepository.requeueOutdated()
                clipRepository.retryDetails(atOnce = true)
            },
        )
    }

    val engine: VideoEngine by lazy { YtDlpEngine(engineProgram, engineUpdater, engineGate, dispatchers) }
}
