package app.cliptiffin

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkManager
import app.cliptiffin.core.AndroidNetworkMonitor
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.SystemClock
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.whenNotStored
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.LibraryTransfer
import app.cliptiffin.data.Licences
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
import app.cliptiffin.files.AndroidMediaJoiner
import app.cliptiffin.files.AppWiper
import app.cliptiffin.files.Cleanup
import app.cliptiffin.files.FreeSpace
import app.cliptiffin.files.GalleryTarget
import app.cliptiffin.files.MediaPublisher
import app.cliptiffin.files.PhoneFreeSpace
import app.cliptiffin.files.PrivateTarget
import app.cliptiffin.files.StartupRecovery
import app.cliptiffin.files.Thumbnails
import app.cliptiffin.files.WorkDirs
import app.cliptiffin.files.WorkManagerCleanup
import app.cliptiffin.jobs.AndroidQueueNotifier
import app.cliptiffin.jobs.DetailsRunner
import app.cliptiffin.jobs.DownloadNews
import app.cliptiffin.jobs.DownloadQueue
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.JobRunner
import app.cliptiffin.jobs.QueueNotifier
import app.cliptiffin.jobs.WorkDetailsScheduler
import app.cliptiffin.jobs.WorkManagerQueue
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.link.OEmbedClient
import app.cliptiffin.share.OpenFile
import app.cliptiffin.share.OpenOutside
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareOut
import app.cliptiffin.transcript.GroqTranscriptService
import app.cliptiffin.transcript.KeystoreCipher
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.transcript.TranscriptJob
import app.cliptiffin.transcript.TranscriptService
import app.cliptiffin.transcript.serviceKeyFile
import app.cliptiffin.ui.clip.ClipViewModel
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.downloads.DownloadsViewModel
import app.cliptiffin.ui.library.LibraryViewModel
import app.cliptiffin.ui.save.SaveViewModel
import app.cliptiffin.ui.search.SearchViewModel
import app.cliptiffin.ui.settings.LicencesViewModel
import app.cliptiffin.ui.settings.SettingsViewModel
import app.cliptiffin.ui.shareout.ShareViewModel
import app.cliptiffin.ui.storage.StorageViewModel
import app.cliptiffin.ui.theme.rememberInAndroid
import app.cliptiffin.ui.transcript.AddTextViewModel
import app.cliptiffin.ui.transcript.ServiceViewModel
import app.cliptiffin.ui.transcript.TranscriptViewModel
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.PlayFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import okhttp3.OkHttpClient

/**
 * Builds the objects the app shares. Workers and screens get them from ClipTiffinApp.container. What is open is replaced in
 * the tests of the download worker, which must not ask a site.
 */
open class AppContainer(private val context: Context) {

    val dispatchers = AppDispatchers(main = Dispatchers.Main, io = Dispatchers.IO, default = Dispatchers.Default)

    val clock: Clock = SystemClock

    open val network: NetworkMonitor by lazy {
        AndroidNetworkMonitor(context.getSystemService(ConnectivityManager::class.java))
    }

    open val database: ClipTiffinDatabase by lazy { ClipTiffinDatabase.open(context) }

    private val http: OkHttpClient by lazy { OkHttpClient() }

    val resolver: LinkResolver by lazy { LinkResolver(http, dispatchers) }

    val gallery: GalleryTarget by lazy { GalleryTarget(context, dispatchers) }

    val privateFiles: PrivateTarget by lazy { PrivateTarget(context, dispatchers) }

    open val freeSpace: FreeSpace by lazy { PhoneFreeSpace(context) }

    private val settingsScope = CoroutineScope(SupervisorJob() + dispatchers.io)

    open val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(settingsStore(context, settingsScope))
    }

    val clipRepository: ClipRepository by lazy { ClipRepository(database, workDetails, clock) }

    val mediaRepository: MediaRepository by lazy {
        MediaRepository(database, gallery, privateFiles, freeSpace, clock)
    }

    /** A button of the library only needs the rows. What runs them is made when the first of these two is called. */
    val jobRepository: JobRepository by lazy {
        JobRepository(database, { downloadQueue.schedule() }, { downloadQueue.cancel(it) }, clock)
    }

    val transcriptRepository: TranscriptRepository by lazy { TranscriptRepository(database, clock) }

    val searchRepository: SearchRepository by lazy { SearchRepository(database) }

    // --- Phase 4 ---

    /** For work that has to be finished although its screen is gone, such as saving a link. */
    val appScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatchers.default + whenNotStored { messages.show(Words.text(R.string.snack_not_stored)) })

    /** What the owner chose in Settings. Both windows of the app follow it, and Android's own empty one before them. */
    val theme: StateFlow<ThemeChoice> by lazy {
        settingsRepository.settings.map { it.theme }.distinctUntilChanged().onEach(context::rememberInAndroid).stateIn(appScope, SharingStarted.Eagerly, ThemeChoice.SYSTEM)
    }

    val workDetails: WorkDetailsScheduler by lazy { WorkDetailsScheduler({ WorkManager.getInstance(context) }, appScope) }
    val movedClips = MovedClips()

    val detailsRunner: DetailsRunner by lazy {
        DetailsRunner(clipRepository, database.clips(), resolver, OEmbedClient(http, dispatchers), Thumbnails(context, http, dispatchers), movedClips, engine)
    }

    val openOutside: OpenOutside by lazy { OpenOutside(context) }
    val finishedPrompt: FinishedPrompt by lazy { FinishedPrompt(clipRepository, settingsRepository, openOutside, clock) }
    val messages: Messages by lazy { Messages(clock, appScope + dispatchers.main, Messages.recommendedBy(context)) }
    val deletedClips: DeletedClips by lazy {
        DeletedClips(clipRepository, mediaRepository, clock, appScope, tell = ::sayNotRemoved) { jobRunner.removeLeftovers() }
    }
    val transfer: LibraryTransfer by lazy { LibraryTransfer(database, workDetails, clock, dispatchers) }

    fun saveViewModel(saved: SavedStateHandle) = SaveViewModel(clipRepository, settingsRepository, network, finishedPrompt, movedClips, appScope, saved)
    fun libraryViewModel(saved: SavedStateHandle) = LibraryViewModel(clipRepository, jobRepository, finishedPrompt, deletedClips, messages, network, workDetails, appScope, saved, mediaRepository, settingsRepository, cleanup)
    fun clipViewModel(clipId: Long) =
        ClipViewModel(clipId, clipRepository, finishedPrompt, deletedClips, messages, movedClips, network, mediaRepository, jobRepository, settingsRepository, transcriptRepository, jobRunner.progress, jobRunner.details, appScope)
    fun settingsViewModel() = SettingsViewModel(
        transfer, context.contentResolver, messages, clock, dispatchers, appScope, settingsRepository, mediaRepository, engine, engineUpdater, serviceKeys,
        queue = { downloadQueue.schedule() }, wiper = wiper,
    )
    fun storageViewModel() = StorageViewModel(mediaRepository, transcriptRepository, settingsRepository, cleanup, deletedClips, messages, appScope)
    fun licencesViewModel() = LicencesViewModel(licences)

    // --- Storage (phase 9) ---

    val cleanup: Cleanup by lazy { Cleanup(mediaRepository, settingsRepository, clock, WorkManagerCleanup { WorkManager.getInstance(context) }) }

    val licences: Licences by lazy { Licences(context.assets, dispatchers) }

    val wiper: AppWiper by lazy {
        AppWiper(
            downloadQueue, jobRepository, mediaRepository, serviceKeys,
            forgetPlans = {
                WorkManager.getInstance(context).cancelAllWork()
                context.getSystemService(NotificationManager::class.java).cancelAll()
            },
            clearData = { context.getSystemService(ActivityManager::class.java).clearApplicationUserData() },
        )
    }

    /** Only while S-14 isn't open, which says it above its list. */
    private fun sayNotRemoved() =
        messages.show(listOf(Words.text(R.string.err_delete_failed_title)), R.string.action_try_again) { deletedClips.tryAgain() }

    // --- Watching and sharing (phase 7) ---

    val shareOut: ShareOut by lazy { ShareOut(context, mediaRepository, transcriptRepository, dispatchers) }

    val playFile: PlayFile by lazy { PlayFile(clipRepository, mediaRepository, jobRepository, finishedPrompt, OpenFile(shareOut), messages) }

    /** "Share" was tapped in the message after a download. The screens open the sheet and set it back to null. */
    val shareNow = MutableStateFlow<Opening.Share?>(null)

    fun shareViewModel(clipId: Long, first: ShareKind?) =
        ShareViewModel(clipId, first, clipRepository, mediaRepository, jobRepository, shareOut, messages, movedClips, dispatchers, appScope)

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

    open val engine: VideoEngine by lazy { YtDlpEngine(engineProgram, engineUpdater, engineGate, dispatchers) }

    // --- Downloads (phase 6) ---

    /** Is the app itself on the screen? The save sheet over another app doesn't count. */
    val isInFront = MutableStateFlow(false)

    private val workDirs by lazy { WorkDirs(File(context.cacheDir, "work")) }

    val queueNotifier: QueueNotifier by lazy { AndroidQueueNotifier(context) }

    private val downloadNews by lazy {
        DownloadNews(messages, queueNotifier, isInFront, context::getString) { clipId, type -> shareNow.value = Opening.Share(clipId, type) }
    }

    // --- Transcripts (phase 8) ---

    open val serviceKeys: ServiceKeyStore by lazy { ServiceKeyStore(serviceKeyFile(context, settingsScope), KeystoreCipher(), dispatchers) }

    /** Tests on a phone replace it: no test ever asks the real one. */
    open val transcriptService: TranscriptService by lazy { GroqTranscriptService(http, serviceKeys, dispatchers, clock) }

    private val joiner by lazy { AndroidMediaJoiner(freeSpace, dispatchers) }

    private val transcriptJob by lazy {
        TranscriptJob(
            database, engine, transcriptService, joiner, mediaRepository, transcriptRepository, settingsRepository, serviceKeys, network, freeSpace, dispatchers, clock,
            phoneLanguages = { context.resources.configuration.locales.let { list -> List(list.size()) { list[it].language } } },
        )
    }

    fun serviceViewModel(clipId: Long?, saved: SavedStateHandle) =
        ServiceViewModel(clipId, transcriptService, serviceKeys, settingsRepository, jobRepository, movedClips, messages, saved, appScope)
    fun addTextViewModel(clipId: Long) =
        AddTextViewModel(clipId, transcriptRepository, jobRepository, context.contentResolver, messages, movedClips, dispatchers, appScope)
    fun transcriptViewModel(clipId: Long, line: Int?, saved: SavedStateHandle) =
        TranscriptViewModel(clipId, line, clipRepository, transcriptRepository, jobRepository, finishedPrompt, context.contentResolver, messages, movedClips, dispatchers, saved, appScope)
    fun searchViewModel(saved: SavedStateHandle) = SearchViewModel(searchRepository, settingsRepository, saved, appScope)

    val jobRunner: JobRunner by lazy {
        JobRunner(
            db = database, clips = clipRepository, media = mediaRepository, moved = movedClips, engine = engine, resolver = resolver, updater = engineUpdater,
            publisher = MediaPublisher(database, joiner, gallery, privateFiles, freeSpace, clock),
            transcripts = transcriptJob, workDirs = workDirs, network = network, settings = settingsRepository, freeSpace = freeSpace, dispatchers = dispatchers, clock = clock,
            onEnded = downloadNews::tell,
        )
    }

    fun downloadsViewModel() = DownloadsViewModel(jobRepository, mediaRepository, jobRunner.progress, jobRunner.details, engineUpdater, settingsRepository, network, messages, clock, appScope)

    val downloadQueue: DownloadQueue by lazy {
        val recovery = StartupRecovery(database, clipRepository, mediaRepository, workDirs, gallery, privateFiles, context.filesDir, context.cacheDir, dispatchers, clock) { messages.undoMs }
        DownloadQueue(
            works = WorkManagerQueue(database.jobs(), settingsRepository, clock) { WorkManager.getInstance(context) },
            network = network, runner = jobRunner, recovery = recovery::run,
        )
    }
}
