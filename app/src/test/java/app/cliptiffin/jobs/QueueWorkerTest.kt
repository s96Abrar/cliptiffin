package app.cliptiffin.jobs

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.cliptiffin.AppContainer
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeNetwork
import app.cliptiffin.fakes.FakeVideoEngine
import app.cliptiffin.fakes.FakeVideoEngine.Companion.failed
import app.cliptiffin.testing.NoRealWork
import com.google.common.truth.Truth.assertThat
import com.google.common.util.concurrent.Futures
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class QueueWorkerTest {

    @get:Rule(order = 0)
    val noRealWork = NoRealWork()

    private class TestContainer(context: Context) : AppContainer(context) {
        override val engine = FakeVideoEngine()
        override val network = FakeNetwork()
        override val freeSpace = FakeFreeSpace()
    }

    private val app: ClipTiffinApp = ApplicationProvider.getApplicationContext()
    private lateinit var container: TestContainer
    private val asked = CopyOnWriteArrayList<ForegroundInfo>()
    private var refused = false

    @Before
    fun prepare() {
        container = TestContainer(app)
        app.container = container
    }

    private fun worker() = TestListenableWorkerBuilder<QueueWorker>(app)
        .setForegroundUpdater(ForegroundUpdater { _, _, info ->
            asked += info
            if (refused) Futures.immediateFailedFuture(IllegalStateException("not allowed")) else Futures.immediateFuture(null)
        })
        .build()

    private suspend fun job(): Long {
        val clip = (container.clipRepository.save("https://youtu.be/aaaaaaaaaaa") as SaveResult.Saved).clipId
        val now = container.clock.now()
        return container.database.jobs().insert(JobEntity(clipId = clip, type = JobType.VIDEO, state = JobState.QUEUED, createdAt = now, updatedAt = now))
    }

    private suspend fun codeOf(job: Long) = container.database.jobs().byId(job)!!.errorCode

    private fun answerWhen(ready: () -> Boolean) {
        container.engine.onDownload = { _, _ ->
            // Real time: the notification comes from another coroutine.
            repeat(200) { if (!ready()) delay(10) }
            failed(ErrorCode.PRIVATE_OR_REMOVED)
        }
    }

    @Test
    fun `in front it shows a notification of the right type`() = runTest {
        val job = job()
        container.isInFront.value = true
        answerWhen { asked.isNotEmpty() }

        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())

        assertThat(asked.single().foregroundServiceType).isEqualTo(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        assertThat(codeOf(job)).isEqualTo(ErrorCode.PRIVATE_OR_REMOVED)
        assertThat(app.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.id == AndroidQueueNotifier.PROGRESS_ID }).isEmpty()
    }

    @Test
    fun `TC-JOB-10 a refused notification changes nothing`() = runTest {
        val job = job()
        refused = true
        container.isInFront.value = true
        answerWhen { asked.isNotEmpty() }
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())
        assertThat(asked).hasSize(1)
        assertThat(codeOf(job)).isEqualTo(ErrorCode.PRIVATE_OR_REMOVED)
    }

    @Test
    fun `TC-JOB-10 in the background it doesn't even ask`() = runTest {
        val job = job()
        answerWhen { true }
        worker().doWork()
        assertThat(asked).isEmpty()
        assertThat(codeOf(job)).isEqualTo(ErrorCode.PRIVATE_OR_REMOVED)
    }

    @Test
    fun `nothing to do, nothing to show`() = runTest {
        container.isInFront.value = true
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())
        assertThat(asked).isEmpty()
    }

    @Test
    fun `Cancel in the notification ends the job`() = runTest {
        val job = job()
        CancelDownloadReceiver.intent(app, job).send()
        shadowOf(Looper.getMainLooper()).idle()
        withContext(container.dispatchers.io) {
            repeat(200) { if (container.database.jobs().byId(job)!!.state != JobState.CANCELLED) delay(10) }
        }
        assertThat(container.database.jobs().byId(job)!!.state).isEqualTo(JobState.CANCELLED)
    }

    @Test
    fun `an exception never reaches WorkManager`() = runTest {
        job()
        container.database.close()
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())
        assertThat(TestListenableWorkerBuilder<QueueWakeWorker>(app).build().doWork()).isEqualTo(ListenableWorker.Result.success())
    }
}
