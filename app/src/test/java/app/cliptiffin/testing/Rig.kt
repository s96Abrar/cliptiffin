package app.cliptiffin.testing

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.core.whenNotStored
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.LibraryTransfer
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.fakes.FakeCipher
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeDailyCleanup
import app.cliptiffin.fakes.FakeEngineUpdater
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaTarget
import app.cliptiffin.fakes.FakeNetwork
import app.cliptiffin.fakes.FakeTranscriptService
import app.cliptiffin.fakes.FakeVideoEngine
import app.cliptiffin.fakes.RecordingQueueScheduler
import app.cliptiffin.fakes.RecordingScheduler
import app.cliptiffin.files.AppWiper
import app.cliptiffin.files.Cleanup
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.QueueStopper
import app.cliptiffin.share.OpenFile
import app.cliptiffin.share.OpenOutside
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareOut
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.ui.clip.ClipViewModel
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.library.LibraryUiState
import app.cliptiffin.ui.library.LibraryViewModel
import app.cliptiffin.ui.save.SaveUiState
import app.cliptiffin.ui.save.SaveViewModel
import app.cliptiffin.ui.search.SearchViewModel
import app.cliptiffin.ui.settings.SettingsViewModel
import app.cliptiffin.ui.shareout.ShareViewModel
import app.cliptiffin.ui.storage.StorageViewModel
import app.cliptiffin.ui.transcript.AddTextViewModel
import app.cliptiffin.ui.transcript.ServiceViewModel
import app.cliptiffin.ui.transcript.TranscriptViewModel
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.PlayFile
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.robolectric.Shadows.shadowOf

/**
 * The real repositories, a real database and the real screens' logic, over a fake clock, network and file store.
 * [later] is the time the clean-up after Undo waits for; it stands still until a test moves it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Rig {
    val context: Context = ApplicationProvider.getApplicationContext()
    val dispatchers = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    val clock = FakeClock()
    val network = FakeNetwork()
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + whenNotStored { messages.show(Words.text(R.string.snack_not_stored)) })
    val later = TestCoroutineScheduler()
    private val laterScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(later))

    val db = ClipTiffinDatabase.open(context, "rig.db")
    val details = RecordingScheduler()
    val queue = RecordingQueueScheduler()
    val gallery = FakeMediaTarget()
    val privateFiles = FakeMediaTarget()
    val clips = ClipRepository(db, details, clock)
    val transcripts = TranscriptRepository(db, clock)
    val media = MediaRepository(db, gallery, privateFiles, FakeFreeSpace(), clock)
    val jobs = JobRepository(db, queue, { }, clock)
    private val store = PreferenceDataStoreFactory.create(scope = appScope) { File(context.filesDir, "rig.preferences_pb") }
    /** True: a full phone. Writing the settings fails as DataStore does it. */
    var settingsFull = false
    val settings = SettingsRepository(object : DataStore<Preferences> by store {
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            if (settingsFull) throw IOException("No space left on device")
            return store.updateData(transform)
        }
    })
    val daily = FakeDailyCleanup()
    val cleanup = Cleanup(media, settings, clock, daily)
    val cipher = FakeCipher()
    val keys = ServiceKeyStore(PreferenceDataStoreFactory.create(scope = appScope) { File(context.filesDir, "rig_key.preferences_pb") }, cipher, dispatchers)
    val service = FakeTranscriptService()
    val moved = MovedClips()
    val outside = OpenOutside(context)
    val messages = Messages(clock, appScope) { it }
    val shareOut = ShareOut(context, media, transcripts, dispatchers)
    val openFile = OpenFile(shareOut)
    val transfer = LibraryTransfer(db, details, clock, dispatchers)
    /** What the running jobs report, and what a failed one says for "Copy details". Tests set them. */
    val progress = MutableStateFlow<Map<Long, EngineProgress>>(emptyMap())
    val jobDetails = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** A new process has a new one: it doesn't know yet that the app came to the front. */
    var finished = prompt()
    fun prompt() = FinishedPrompt(clips, settings, outside, clock)
    fun playFile() = PlayFile(clips, media, jobs, finished, openFile, messages)
    /** How often the owner was told that a file couldn't be deleted. */
    val toldNotRemoved = AtomicInteger()
    val deleted = DeletedClips(clips, media, clock, laterScope, tell = { toldNotRemoved.incrementAndGet() })

    private val pages = mutableListOf<ViewModel>()

    /** Every screen's logic goes through here, so that [close] can wait for it. */
    fun <T : ViewModel> page(model: T): T = model.also { pages += it }

    fun library(saved: SavedStateHandle = SavedStateHandle()) = page(LibraryViewModel(clips, jobs, finished, deleted, messages, network, details, appScope, saved, media, settings, cleanup))
    fun clipPage(id: Long) = page(ClipViewModel(id, clips, finished, deleted, messages, moved, network, media, jobs, settings, transcripts, progress, jobDetails, appScope))
    fun save(saved: SavedStateHandle = SavedStateHandle()) = page(SaveViewModel(clips, settings, network, finished, moved, appScope, saved))

    fun sharePage(id: Long, first: ShareKind? = null) = page(ShareViewModel(id, first, clips, media, jobs, shareOut, messages, moved, dispatchers, appScope))

    fun storagePage() = page(StorageViewModel(media, transcripts, settings, cleanup, deleted, messages, appScope))
    val engine = FakeVideoEngine()
    val updater = FakeEngineUpdater()
    /** What "Delete everything" asked Android for, in order. */
    val wiped = CopyOnWriteArrayList<String>()
    fun settingsPage(): SettingsViewModel {
        val stopped = object : QueueStopper {
            override suspend fun <T> whileStopped(block: suspend () -> T): T = block()
            override suspend fun removeLeftovers() = Unit
        }
        val wiper = AppWiper(stopped, jobs, media, keys, forgetPlans = { wiped += "plans" }, clearData = { wiped += "clear"; true })
        return page(SettingsViewModel(transfer, context.contentResolver, messages, clock, dispatchers, appScope, settings, media, engine, updater, keys, queue, wiper))
    }

    fun serviceSheet(id: Long?, saved: SavedStateHandle = SavedStateHandle()) = page(ServiceViewModel(id, service, keys, settings, jobs, moved, messages, saved, appScope))
    fun addText(id: Long) = page(AddTextViewModel(id, transcripts, jobs, context.contentResolver, messages, moved, dispatchers, appScope))
    fun reader(id: Long, line: Int? = null, saved: SavedStateHandle = SavedStateHandle()) =
        page(TranscriptViewModel(id, line, clips, transcripts, jobs, finished, context.contentResolver, messages, moved, dispatchers, saved, appScope))
    fun searchPage(saved: SavedStateHandle = SavedStateHandle(), pause: suspend () -> Unit = { }) = page(SearchViewModel(SearchRepository(db), settings, saved, appScope, pause))

    /** [n]: 1 to 9. Saved [n] minutes ago, so 1 is the newest. */
    suspend fun clip(
        n: Int, platform: Platform = Platform.YOUTUBE, state: WatchState = WatchState.NOT_WATCHED, title: String? = "Clip $n", durationMs: Long? = n * 60_000L,
        openedAt: Long? = null,
    ): Long {
        val address = if (platform == Platform.YOUTUBE) "https://www.youtube.com/watch?v=aaaaaaaaaa$n" else "https://www.facebook.com/reel/10000$n"
        return db.clips().insert(
            ClipEntity(
                mediaKey = if (platform == Platform.YOUTUBE) "yt:aaaaaaaaaa$n" else "fb:10000$n", platform = platform, canonicalUrl = address,
                originalUrl = if (platform == Platform.YOUTUBE) address else "https://www.facebook.com/share/r/abc$n/",
                needsResolve = false, title = title, durationMs = durationMs, savedAt = clock.now() - n * 60_000L, watchState = state,
                watchedAt = clock.now().takeIf { state == WatchState.WATCHED }, lastOpenedAt = openedAt,
            ),
        ).also { db.clips().insertSearchRow(ClipFtsEntity(it, title.orEmpty(), "", "")) }
    }

    suspend fun file(clipId: Long, kind: MediaKind = MediaKind.VIDEO, bytes: Long = 1_000, protected: Boolean = false): Long {
        val uri = "content://fake/$clipId-$kind"
        gallery.files[uri] = bytes
        return db.media().insert(
            MediaFileEntity(clipId = clipId, kind = kind, uri = uri, inGallery = true, mime = "video/mp4", sizeBytes = bytes, lastUsedAt = 0, createdAt = 0, isProtected = protected),
        )
    }

    /**
     * From now on SQLite finds no room for this kind of write, such as "UPDATE ON media_file", and says so itself. All others
     * still work, as on a phone where a file was just deleted.
     */
    fun fillPhone(write: String) {
        val database = db.openHelper.writableDatabase
        database.execSQL("CREATE TABLE filler (stuff BLOB)")
        database.execSQL("CREATE TRIGGER no_room BEFORE $write BEGIN INSERT INTO filler VALUES (zeroblob(4000000)); END")
        // A transaction always uses the connection that writes; the limit counts for that one only.
        database.beginTransaction()
        try {
            val pages = database.query("PRAGMA page_count").use { it.moveToFirst(); it.getInt(0) }
            database.query("PRAGMA max_page_count = ${pages + 100}").use { it.moveToFirst() }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    /** Makes the phone believe that [name] is installed and opens web links. */
    fun install(name: String, launcher: Boolean = true) {
        val packages = shadowOf(context.packageManager)
        val page = ComponentName(name, "$name.Page")
        packages.addActivityIfNotPresent(page)
        packages.addIntentFilterForActivity(page, IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
            addDataScheme("https")
        })
        if (launcher) packages.addIntentFilterForActivity(page, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    /** Makes the phone believe that [name] is installed and takes whatever is shared. */
    fun installTaker(name: String) {
        val packages = shadowOf(context.packageManager)
        val page = ComponentName(name, "$name.Take")
        packages.addActivityIfNotPresent(page)
        packages.addIntentFilterForActivity(page, IntentFilter(Intent.ACTION_SEND).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("*/*")
        })
    }

    /** A file in the app's own folder, as it is stored with the gallery switched off. */
    suspend fun privateFile(clipId: Long, kind: MediaKind = MediaKind.VIDEO): File {
        forgetProviderFolders()
        val (name, mime) = if (kind == MediaKind.VIDEO) "$clipId.mp4" to "video/mp4" else "$clipId.m4a" to "audio/mp4"
        val file = File(context.filesDir, "media/$name").apply { parentFile!!.mkdirs(); writeText("x") }
        val uri = android.net.Uri.fromFile(file).toString()
        privateFiles.files[uri] = 1
        db.media().insert(MediaFileEntity(clipId = clipId, kind = kind, uri = uri, inGallery = false, mime = mime, sizeBytes = 1, lastUsedAt = 0, createdAt = 0))
        return file
    }

    /** Waits for whatever still reads: an answer from a closed database would fail some later test, in another class. */
    suspend fun close() = withContext(NonCancellable) {
        val scopes = pages.map { it.viewModelScope } + appScope + laterScope
        scopes.forEach { it.cancel() }
        scopes.forEach { it.coroutineContext.job.join() }
        db.close()
    }
}

/** FileProvider remembers the folders of the first test that asked it, and every test has its own. */
fun forgetProviderFolders() {
    val kept = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
    (kept.get(null) as MutableMap<*, *>).clear()
}

/** Runs [test] with a fresh [Rig]. Main is unconfined, so what a ViewModel starts runs at once. */
@OptIn(ExperimentalCoroutinesApi::class)
fun rigTest(test: suspend TestScope.(Rig) -> Unit) = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
    val rig = Rig()
    try {
        test(rig)
    } finally {
        rig.close()
        Dispatchers.resetMain()
    }
}

suspend fun LibraryViewModel.ready(until: (LibraryUiState.Ready) -> Boolean = { true }): LibraryUiState.Ready =
    state.first { it is LibraryUiState.Ready && until(it) } as LibraryUiState.Ready

suspend fun SaveViewModel.done(): SaveUiState.Done = state.first { it is SaveUiState.Done } as SaveUiState.Done

suspend fun Rig.jobTypes(): List<JobType> = db.jobs().observe().first().map { it.job.type }

/** For work in the app's scope that shows no flow. [check] asks the database, so every round really waits. */
suspend fun until(check: suspend () -> Boolean) {
    val end = System.nanoTime() + 20_000_000_000
    while (!check()) {
        check(System.nanoTime() < end) { "Never happened" }
        yield()
    }
}
