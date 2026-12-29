package app.cliptiffin.files

import android.database.sqlite.SQLiteFullException
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.jobs.DownloadQueue
import app.cliptiffin.jobs.JobCanceller
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.QueueWorks
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The rules of TRD section 11.2 on a computer. What Android does with the app's storage is a test on the emulator. */
@RunWith(RobolectricTestRunner::class)
class AppWiperTest {
    private val events = mutableListOf<String>()
    private var refused = false
    private val works = object : QueueWorks {
        override suspend fun schedule() = Unit
        override suspend fun askLater() = Unit
    }

    private fun QueueRig.queue() = DownloadQueue(works, network, runner) { recovery().run() }

    private fun QueueRig.wiper(queue: DownloadQueue, jobs: JobRepository = this.jobs) = AppWiper(
        queue, jobs, media, keys, forgetPlans = { events += "plans" },
        clearData = { events += "clear, ${store.files.size + store.pending.size} files left, key usable ${!cipher.lost}"; !refused },
    )

    private suspend fun QueueRig.stored(n: Int, hidden: Boolean = false): String {
        val uri = "content://fake/$n.mp4"
        store.files[uri] = 100
        db.media().insert(
            MediaFileEntity(
                clipId = clip(n), kind = MediaKind.VIDEO, uri = uri, inGallery = true, mime = "video/mp4", sizeBytes = 100, lastUsedAt = 0, createdAt = 0,
                isProtected = n == 1, deletedAt = if (hidden) clock.now() else null,
            ),
        )
        return uri
    }

    @Test
    fun `TC-SET-4 files first, then the key, then the app's storage`() = queueTest { rig ->
        rig.keys.write("gsk_testTESTtest")
        rig.stored(1)                                                   // protected ones too: the owner said everything
        rig.stored(2, hidden = true)
        rig.store.files["content://fake/in-trash.mp4"] = 1
        rig.db.trash().add(listOf(TrashEntity("content://fake/in-trash.mp4", 0)))
        rig.store.files["content://fake/nobody-knows-it.mp4"] = 1
        rig.store.pending += "content://fake/unfinished.mp4"
        assertThat(rig.wiper(rig.queue()).deleteEverything(evenIfFilesRemain = false)).isEqualTo(WipeResult.Closing)
        assertThat(events).containsExactly("plans", "clear, 0 files left, key usable false").inOrder()
    }

    @Test
    fun `TC-SET-4 a file that can't be deleted stops it, and everything else stays usable`() = queueTest { rig ->
        rig.keys.write("gsk_testTESTtest")
        rig.stored(1)
        val stuck = rig.stored(2)
        rig.store.stuck += stuck
        val wiper = rig.wiper(rig.queue())
        assertThat(wiper.deleteEverything(evenIfFilesRemain = false)).isEqualTo(WipeResult.FilesRemain(listOf(stuck)))
        assertThat(events).isEmpty()
        assertThat(rig.keys.hasKey.first()).isTrue()
        assertThat(rig.media.files().first().map { it.clipTitle }).containsExactly("Clip 2")
        assertThat(rig.clips.clip(rig.db.clips().byKey("yt:aaaaaaaaaa1")!!.id).first()).isNotNull()
        // "Try again" finds it gone, and "Delete the rest" doesn't mind.
        assertThat(wiper.deleteEverything(evenIfFilesRemain = true)).isEqualTo(WipeResult.Closing)
        assertThat(events.last()).isEqualTo("clear, 1 files left, key usable false")
        rig.store.stuck.clear()
        assertThat(wiper.deleteEverything(evenIfFilesRemain = false)).isEqualTo(WipeResult.Closing)
        assertThat(events.last()).startsWith("clear, 0 files left")
    }

    @Test
    fun `TC-SET-4 a gallery that throws for one file`() = queueTest { rig ->
        val bad = rig.stored(1)
        rig.stored(2)
        rig.store.failing += bad
        assertThat(rig.wiper(rig.queue()).deleteEverything(false)).isEqualTo(WipeResult.FilesRemain(listOf(bad)))
        assertThat(rig.store.files.keys).containsExactly(bad)
    }

    @Test
    fun `TC-SET-4 during a download`() = queueTest { rig ->
        val running = rig.job(rig.clip(1))
        val waiting = rig.job(rig.clip(2), JobType.AUDIO, null)
        val queue = rig.queue()
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { _, _ -> there.complete(Unit); awaitCancellation() }
        val worker = launch { queue.work {} }
        there.await()
        assertThat(rig.wiper(queue).deleteEverything(false)).isEqualTo(WipeResult.Closing)
        worker.join()
        assertThat(rig.row(running)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(rig.row(waiting)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(rig.engine.downloads).hasSize(1)
        assertThat(rig.folder(running).exists()).isFalse()
    }

    @Test
    fun `TC-SET-4 a file that is just being published goes too`() = queueTest { rig ->
        rig.job(rig.clip(1))
        val queue = rig.queue()
        val there = CompletableDeferred<Unit>()
        val goOn = CompletableDeferred<Unit>()
        rig.gallery.onStep = { if (it == "after write") { there.complete(Unit); goOn.await() } }
        val worker = launch { queue.work {} }
        there.await()
        assertThat(rig.store.pending).hasSize(1)
        val wipe = launch { rig.wiper(queue).deleteEverything(false) }
        goOn.complete(Unit)
        wipe.join()
        worker.join()
        assertThat(rig.store.files).isEmpty()
        assertThat(rig.store.pending).isEmpty()
        assertThat(events.last()).startsWith("clear, 0 files left")
    }

    @Test
    fun `TC-SET-4 a text being written down is stopped`() = queueTest { rig ->
        rig.keys.write("gsk_testTESTtest")
        rig.settings.update { it.copy(consentedService = app.cliptiffin.core.ServiceId.GROQ) }
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { req, _ -> rig.fetched(req) }
        rig.service.onTranscribe = { there.complete(Unit); awaitCancellation() }
        val id = rig.job(rig.clip(1), JobType.TRANSCRIPT, null)
        val queue = rig.queue()
        val worker = launch { queue.work {} }
        there.await()
        assertThat(rig.wiper(queue).deleteEverything(false)).isEqualTo(WipeResult.Closing)
        worker.join()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.CANCELLED)
        assertThat(rig.service.sent).hasSize(1)
    }

    @Test
    fun `TC-SET-4 a program that doesn't end is not waited for longer than fifteen seconds`() = queueTest { rig ->
        rig.job(rig.clip(1))
        val queue = rig.queue()
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { req, _ -> there.complete(Unit); withContext(NonCancellable) { delay(120_000) }; rig.fetched(req) }
        val worker = launch { queue.work {} }
        there.await()
        val start = rig.clock.now()
        assertThat(queue.whileStopped { rig.clock.now() - start }).isEqualTo(15_000)
        assertThat(rig.wiper(queue).deleteEverything(false)).isEqualTo(WipeResult.Closing)
        worker.join()
        assertThat(rig.store.files).isEmpty()
    }

    @Test
    fun `TC-SET-4 while files are deleted nothing new starts, and afterwards it does again`() = queueTest { rig ->
        rig.stored(3)
        val queue = rig.queue()
        rig.gallery.onStep = { if (it == "before delete") { rig.job(rig.clip(4)); queue.work { error("a download during the clean-up") } } }
        refused = true
        assertThat(rig.wiper(queue).deleteEverything(false)).isEqualTo(WipeResult.Refused)
        assertThat(rig.engine.downloads).isEmpty()
        queue.work {}
        assertThat(rig.engine.downloads).hasSize(1)
    }

    @Test
    fun `TC-SET-4 killed half-way, the library has what is left and nothing else`() = queueTest { rig ->
        val uris = (1..3).map { rig.stored(it) }
        rig.gallery.onStep = { if (it == "before delete" && rig.store.files.size == 2) rig.gallery.killAt = "before delete" }
        val process = rig.processScope.launch { rig.wiper(rig.queue()).deleteEverything(false) }
        rig.until("the kill") { rig.gallery.hits == 1 }
        assertThat(process.isCompleted).isFalse()
        rig.gallery.killAt = null
        rig.gallery.onStep = {}
        assertThat(events).isEmpty()
        assertThat(rig.media.files().first().size).isEqualTo(rig.store.files.size)
        assertThat(rig.store.files.keys).containsExactlyElementsIn(uris.drop(1))
        // Doing it again works.
        rig.runner = rig.newRunner()
        assertThat(rig.wiper(rig.queue()).deleteEverything(false)).isEqualTo(WipeResult.Closing)
    }

    @Test
    fun `TC-SET-4 a phone too full to cancel the jobs`() = queueTest { rig ->
        rig.stored(1)
        val id = rig.job(rig.clip(2))
        val queue = rig.queue()
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { _, _ -> there.complete(Unit); awaitCancellation() }
        val worker = launch { queue.work {} }
        there.await()
        val full = JobRepository(rig.db, rig.scheduler, JobCanceller { throw SQLiteFullException() }, rig.clock)
        assertThat(rig.wiper(queue, full).deleteEverything(false)).isEqualTo(WipeResult.Closing)
        worker.join()
        assertThat(rig.row(id)!!.state).isNotEqualTo(JobState.RUNNING)
        assertThat(rig.store.files).isEmpty()
    }
}
