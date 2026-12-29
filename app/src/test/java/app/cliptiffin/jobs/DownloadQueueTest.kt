package app.cliptiffin.jobs

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.NetworkState
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DownloadQueueTest {

    /** Remembers what was asked for. [onSchedule] can act like WorkManager. */
    private class Works : QueueWorks {
        val calls = mutableListOf<String>()
        var onSchedule: suspend () -> Unit = {}
        override suspend fun schedule() {
            calls += "schedule"
            onSchedule()
        }
        override suspend fun askLater() {
            calls += "later"
        }
    }

    private val works = Works()
    private val recoveries = AtomicInteger()
    private fun QueueRig.queue() = DownloadQueue(works, network, runner) { recoveries.incrementAndGet(); recovery().run() }

    @Test
    fun `it recovers once, before it looks for work`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.db.jobs().start(id, rig.clock.now())                        // killed while it ran: nothing is QUEUED
        val queue = rig.queue()

        queue.work {}
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
        queue.work {}
        assertThat(recoveries.get()).isEqualTo(1)
    }

    @Test
    fun `nothing to do, no notification and no circle`() = queueTest { rig ->
        var told = 0
        rig.network.state.value = NetworkState.METERED
        rig.job(rig.clip(1))
        rig.queue().work { told++ }
        assertThat(told).isEqualTo(0)
        assertThat(works.calls).containsExactly("later")
    }

    @Test
    fun `it gives the network ten seconds`() = queueTest { rig ->
        rig.network.state.value = NetworkState.OFFLINE
        val id = rig.job(rig.clip(1))
        val run = launch { rig.queue().work {} }
        delay(9_000)
        rig.network.state.value = NetworkState.UNMETERED
        run.join()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.DONE)
    }

    @Test
    fun `TC-JOB-15 a second worker leaves at once`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        val queue = rig.queue()
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { _, _ -> there.complete(Unit); awaitCancellation() }
        val first = launch { queue.work {} }
        there.await()

        queue.work { error("two at once") }

        assertThat(rig.row(id)!!.state).isEqualTo(JobState.RUNNING)
        first.cancelAndJoin()
        // Stopped by Android: the job waits, and new work is asked for although this coroutine is cancelled.
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.QUEUED)
        assertThat(works.calls).containsExactly("schedule")
    }

    @Test
    fun `TC-JOB-9 a job added at the last moment runs without another tap`() = queueTest { rig ->
        rig.job(rig.clip(1))
        val queue = rig.queue()
        var late: Long? = null
        // The run has looked for the last time, and still has the lock when the job comes. A worker that starts now
        // would find the lock taken, so the first run has to ask again after letting go.
        works.onSchedule = { if (late == null) { late = rig.job(rig.clip(2)); works.onSchedule = {}; queue.work {} } }
        queue.work {}
        assertThat(rig.row(late!!)!!.state).isEqualTo(JobState.DONE)
        assertThat(works.calls).containsExactly("schedule", "schedule")
    }

    @Test
    fun `the app in front plans the work, and recovers after five seconds when no worker did`() = queueTest { rig ->
        val orphan = File(rig.context.cacheDir, "work/77").apply { mkdirs() }
        val queue = rig.queue()
        val start = rig.clock.now()
        queue.appInFront()
        assertThat(rig.clock.now() - start).isEqualTo(5_000)
        assertThat(recoveries.get()).isEqualTo(1)
        assertThat(orphan.exists()).isFalse()
        assertThat(works.calls).containsExactly("schedule", "schedule")

        queue.appInFront()
        assertThat(recoveries.get()).isEqualTo(1)
    }

    @Test
    fun `it stays away from recovery when the app leaves at once`() = queueTest { rig ->
        val run = launch { rig.queue().appInFront() }
        delay(4_000)
        run.cancelAndJoin()
        assertThat(recoveries.get()).isEqualTo(0)
    }

    // ---- What WorkManager is asked for ----

    @Test
    fun `TC-JOB-20 mobile data, a video waits for Wi-Fi and a text doesn't`() = queueTest { rig ->
        rig.job(rig.clip(1))
        val onlyVideo = planFor(rig.db.jobs().queued(), rig.clock.now(), wifiOnly = true)
        assertThat(onlyVideo).isEqualTo(QueuePlan(anyNetwork = false, wifi = true, wakeInMs = null))

        val text = rig.job(rig.clip(2), JobType.TRANSCRIPT, null)
        assertThat(planFor(rig.db.jobs().queued(), rig.clock.now(), wifiOnly = true)).isEqualTo(QueuePlan(true, true, null))
        assertThat(planFor(rig.db.jobs().queued(), rig.clock.now(), wifiOnly = false)).isEqualTo(QueuePlan(true, false, null))
        rig.network.state.value = NetworkState.METERED
        assertThat(rig.db.jobs().nextDue(rig.clock.now(), unmetered = false, wifiOnly = true)!!.id).isEqualTo(text)
    }

    @Test
    fun `a pause wakes the queue, also beside a job that waits for Wi-Fi`() = queueTest { rig ->
        val now = rig.clock.now() + 10
        rig.job(rig.clip(1))
        val pausing = rig.job(rig.clip(2))
        rig.db.jobs().start(pausing, now)
        rig.db.jobs().retryLater(pausing, now + 30_000, now)
        assertThat(planFor(rig.db.jobs().queued(), now, wifiOnly = true)).isEqualTo(QueuePlan(false, true, 30_000))
        // The clock was set back by a day: the job isn't held up for it.
        assertThat(planFor(rig.db.jobs().queued(), now - 86_400_000, wifiOnly = true)).isEqualTo(QueuePlan(false, true, null))
        assertThat(rig.db.jobs().nextDue(now - 86_400_000, unmetered = true, wifiOnly = true)).isNotNull()
    }
}
