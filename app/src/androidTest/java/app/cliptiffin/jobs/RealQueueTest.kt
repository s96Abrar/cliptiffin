package app.cliptiffin.jobs

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.cliptiffin.AppContainer
import app.cliptiffin.MainActivity
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.fakes.FakeNetwork
import app.cliptiffin.fakes.FakeVideoEngine
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.assertPlays
import app.cliptiffin.testing.sample
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The whole queue on a real Android: worker, foreground service, notification, joining, gallery. Only the site is invented. */
@RunWith(AndroidJUnit4::class)
class RealQueueTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val mayNotify: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private class TestContainer(context: Context, real: AppContainer) : AppContainer(context) {
        override val database = real.database
        override val settingsRepository = real.settingsRepository
        override val network = FakeNetwork()
        override val engine = FakeVideoEngine()
    }

    private val app = clean.app
    private lateinit var real: AppContainer
    private lateinit var container: TestContainer
    private val notifications = app.getSystemService(NotificationManager::class.java)

    @Before
    fun prepare() {
        // Like CleanApp's, but workers run on their own threads as in the app.
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().build(), WorkManagerTestInitHelper.ExecutorsMode.PRESERVE_EXECUTORS)
        real = app.container
        container = TestContainer(app, real)
        app.container = container
    }

    @After
    fun restore() {
        app.container = real
    }

    /** The database and the service answer in real time. */
    private suspend fun <T : Any> until(what: String, find: suspend () -> T?): T = withContext(container.dispatchers.io) {
        repeat(300) { find()?.let { return@withContext it } ?: delay(100) }
        error("Never: $what")
    }

    private suspend fun download(type: JobType, title: String): Pair<JobEntity, MediaFileEntity> {
        val clip = (container.clipRepository.save("https://youtu.be/aaaaaaaaaaa") as SaveResult.Saved).clipId
        container.clipRepository.applyBasic(clip, BasicDetails(title, "Author", null))
        val id = (container.jobRepository.enqueue(clip, type, VideoQuality.P480) as EnqueueResult.Added).jobId
        val work = until("work for the queue") { queueWork().firstOrNull { !it.state.isFinished } }
        WorkManagerTestInitHelper.getTestDriver(app)!!.setAllConstraintsMet(work.id)
        val job = until("the end of the job") { container.database.jobs().byId(id)?.takeIf { it.state == JobState.DONE || it.state == JobState.FAILED } }
        assertThat(job.errorCode).isNull()
        until("the end of the worker") { queueWork().firstOrNull { it.id == work.id && it.state == WorkInfo.State.SUCCEEDED } }
        return job to container.database.media().ofKind(clip, if (type == JobType.VIDEO) MediaKind.VIDEO else MediaKind.AUDIO)!!
    }

    private fun queueWork() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(WorkManagerQueue.WIFI).get()

    /** The finished notification of clip 1 has the same number, but a tag. */
    private fun progress(): Notification? = notifications.activeNotifications.firstOrNull { it.tag == null && it.id == AndroidQueueNotifier.PROGRESS_ID }?.notification

    @Test
    fun TC_JOB_14_and_TC_CLN_5_a_real_worker_downloads_in_the_foreground() = runTest(timeout = 3.minutes) {
        clean.firstRun(done = true)
        val leftItem = container.gallery.createPending(MediaKind.VIDEO, "left over.mp4", "video/mp4")
        val leftFolder = File(app.cacheDir, "work/999999").apply { mkdirs() }
        var sawService = false
        container.engine.onDownload = { request, _ ->
            until("the notification of the service") { progress()?.takeIf { it.flags and Notification.FLAG_FOREGROUND_SERVICE != 0 } }
            sawService = true
            // Tidied up before the first job, and this job's own folder is still here.
            assertThat(container.gallery.pendingUris()).doesNotContain(leftItem)
            assertThat(leftFolder.exists()).isFalse()
            assertThat(request.workDir.isDirectory).isTrue()
            Outcome.Ok(DownloadedMedia(sample("sample-video.mp4", File(request.workDir, "media.1.mp4")), sample("sample-audio.m4a", File(request.workDir, "media.2.m4a"))))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            val (job, file) = download(JobType.VIDEO, "Queue: test/1")
            try {
                assertThat(sawService).isTrue()
                until("no notification") { if (progress() == null) true else null }
                assertThat(File(app.cacheDir, "work/${job.id}").exists()).isFalse()
                // TC-FILE-1
                val columns = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.DISPLAY_NAME)
                app.contentResolver.query(file.uri.toUri(), columns, null, null, null)!!.use { row ->
                    assertThat(row.moveToFirst()).isTrue()
                    assertThat((0..2).map(row::getString)).containsExactly("Movies/ClipTiffin/", "video/mp4", "0").inOrder()
                    assertThat(row.getString(3)).endsWith("[aaaaaaaaaaa].mp4")
                }
                assertThat(file.height).isEqualTo(180)
                assertPlays(file.uri.toUri(), hasPicture = true, hasSound = true)
            } finally {
                container.gallery.delete(file.uri)
            }
        }
    }

    @Test
    fun TC_FILE_1_sound_kept_private() = runTest(timeout = 3.minutes) {
        clean.firstRun(done = true)
        container.settingsRepository.update { it.copy(showInGallery = false) }
        container.engine.onDownload = { request, _ -> Outcome.Ok(DownloadedMedia(null, sample("sample-audio.m4a", File(request.workDir, "audio.1.m4a")))) }
        val (_, file) = download(JobType.AUDIO, "Queue test 2")
        try {
            assertThat(file.uri).startsWith("file://${app.filesDir}/media/")
            assertThat(file.inGallery).isFalse()
            assertPlays(file.uri.toUri(), hasPicture = false, hasSound = true)
        } finally {
            container.privateFiles.delete(file.uri)
        }
    }
}
