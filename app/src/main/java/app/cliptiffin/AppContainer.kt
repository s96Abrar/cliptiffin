package app.cliptiffin

import android.content.Context
import android.net.ConnectivityManager
import app.cliptiffin.core.AndroidNetworkMonitor
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.SystemClock
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.DetailsScheduler
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.settingsStore
import app.cliptiffin.files.GalleryTarget
import app.cliptiffin.files.PhoneFreeSpace
import app.cliptiffin.files.PrivateTarget
import app.cliptiffin.jobs.JobCanceller
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.QueueScheduler
import app.cliptiffin.link.LinkResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/** Builds the objects the app shares. Workers and screens get them from ClipTiffinApp.container. */
class AppContainer(context: Context) {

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

    // Phase 4 (details) and phase 6 (downloads) replace these three. Until then they do nothing.
    private val detailsScheduler = object : DetailsScheduler {
        override fun schedule() = Unit
    }
    private val queueScheduler = object : QueueScheduler {
        override suspend fun schedule() = Unit
    }
    private val jobCanceller = JobCanceller { }

    val clipRepository: ClipRepository by lazy { ClipRepository(database, detailsScheduler, clock) }

    val mediaRepository: MediaRepository by lazy {
        MediaRepository(database, gallery, privateFiles, freeSpace, clock)
    }

    val jobRepository: JobRepository by lazy { JobRepository(database, queueScheduler, jobCanceller, clock) }

    val transcriptRepository: TranscriptRepository by lazy { TranscriptRepository(database, clock) }

    val searchRepository: SearchRepository by lazy { SearchRepository(database) }
}
