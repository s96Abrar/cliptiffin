package app.cliptiffin.jobs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import app.cliptiffin.testing.NoRealWork
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkDetailsSchedulerTest {

    @get:Rule(order = 0)
    val noRealWork = NoRealWork()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = WorkDetailsScheduler({ WorkManager.getInstance(context) }, CoroutineScope(Dispatchers.Unconfined))

    private fun work(name: String): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()

    // WorkInfo doesn't carry constraints; the stored work spec does.
    private fun storedNetwork(info: WorkInfo): NetworkType? =
        WorkManagerImpl.getInstance(context).workDatabase.workSpecDao().getWorkSpec(info.id.toString())?.constraints?.requiredNetworkType

    @Test
    fun `schedule queues one details run that waits for a network`() {
        scheduler.schedule()

        val entries = work(WorkDetailsScheduler.NOW)
        assertThat(entries).hasSize(1)
        assertThat(entries[0].state).isEqualTo(WorkInfo.State.ENQUEUED)
        assertThat(storedNetwork(entries[0])).isEqualTo(NetworkType.CONNECTED)
        assertThat(entries[0].initialDelayMillis).isEqualTo(0L)
    }

    @Test
    fun `a second schedule is appended, nothing is lost`() {
        scheduler.schedule()
        scheduler.schedule()

        val entries = work(WorkDetailsScheduler.NOW)
        assertThat(entries).hasSize(2)
        // The list has no fixed order: one run waits, the other is blocked behind it.
        assertThat(entries.map { it.state }).containsExactly(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED)
    }

    @Test
    fun `scheduleAgain twice keeps exactly one retry, after a minute`() {
        scheduler.scheduleAgain()
        scheduler.scheduleAgain()

        val retries = work(WorkDetailsScheduler.AGAIN)
        assertThat(retries).hasSize(1)
        assertThat(retries[0].state.isFinished).isFalse()
        assertThat(retries[0].initialDelayMillis).isEqualTo(60_000L)
        assertThat(work(WorkDetailsScheduler.NOW)).isEmpty()
    }
}
