package app.cliptiffin.jobs

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import app.cliptiffin.core.JobType
import app.cliptiffin.testing.NoRealWork
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkManagerQueueTest {

    @get:Rule(order = 0)
    val noRealWork = NoRealWork()

    private fun QueueRig.works() = WorkManagerQueue(db.jobs(), settings, clock) { WorkManager.getInstance(context) }
    private fun QueueRig.work(name: String): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()
    private fun QueueRig.spec(info: WorkInfo) = WorkManagerImpl.getInstance(context).workDatabase.workSpecDao().getWorkSpec(info.id.toString())!!

    @Test
    fun `each kind of job gets its own work, and none carries data`() = queueTest { rig ->
        rig.job(rig.clip(1))
        rig.job(rig.clip(2), JobType.TRANSCRIPT, null)
        rig.works().schedule()

        val any = rig.spec(rig.work(WorkManagerQueue.ANY_NETWORK).single())
        val wifi = rig.spec(rig.work(WorkManagerQueue.WIFI).single())
        assertThat(any.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(wifi.constraints.requiredNetworkType).isEqualTo(NetworkType.UNMETERED)
        for (spec in listOf(any, wifi)) {
            assertThat(spec.input.keyValueMap).isEmpty()
            assertThat(spec.backoffPolicy to spec.backoffDelayDuration).isEqualTo(BackoffPolicy.LINEAR to 10_000L)
        }
        assertThat(rig.work(WorkManagerQueue.WAKE)).isEmpty()
    }

    @Test
    fun `work that waits is enough for any number of jobs`() = queueTest { rig ->
        repeat(3) {
            rig.job(rig.clip(it + 1))
            rig.works().schedule()
        }
        assertThat(rig.work(WorkManagerQueue.WIFI)).hasSize(1)
    }

    @Test
    fun `nothing waits, nothing is planned`() = queueTest { rig ->
        rig.works().schedule()
        rig.works().askLater()
        for (name in listOf(WorkManagerQueue.ANY_NETWORK, WorkManagerQueue.WIFI, WorkManagerQueue.WAKE)) assertThat(rig.work(name)).isEmpty()
    }

    @Test
    fun `asking later is one wake after a minute`() = queueTest { rig ->
        rig.job(rig.clip(1))
        repeat(2) { rig.works().askLater() }
        assertThat(rig.work(WorkManagerQueue.WAKE).single { !it.state.isFinished }.initialDelayMillis).isEqualTo(60_000)
    }
}
