package app.cliptiffin.engine

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EngineGateTest {

    @Test
    fun `one details call and one download at a time, side by side`() = runTest {
        val gate = EngineGate()
        val open = CompletableDeferred<Unit>()
        var details = 0
        var downloads = 0
        repeat(3) { launch { gate.details { details++; open.await() } } }
        repeat(3) { launch { gate.download { downloads++; open.await() } } }
        runCurrent()
        assertThat(details to downloads).isEqualTo(1 to 1)
        open.complete(Unit)
        runCurrent()
        assertThat(details to downloads).isEqualTo(3 to 3)
    }

    @Test
    fun `TC-ENG-4 an update waits for the download, and details go on meanwhile`() = runTest {
        val gate = EngineGate()
        val download = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        launch { gate.download { download.await(); events += "download" } }
        runCurrent()
        launch { gate.exclusive { events += "update" } }
        runCurrent()
        launch { gate.details { events += "details" } }
        runCurrent()
        assertThat(events).containsExactly("details")
        download.complete(Unit)
        runCurrent()
        assertThat(events).containsExactly("details", "download", "update").inOrder()
    }

    @Test
    fun `TC-ENG-4 nothing starts during an update`() = runTest {
        val gate = EngineGate()
        val update = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        launch { gate.exclusive { update.await(); events += "update" } }
        runCurrent()
        launch { gate.details { events += "details" } }
        launch { gate.download { events += "download" } }
        runCurrent()
        assertThat(events).isEmpty()
        assertThat(gate.exclusiveOrSkip { "ran" }).isNull()
        update.complete(Unit)
        runCurrent()
        assertThat(events.first()).isEqualTo("update")
        assertThat(events).hasSize(3)
    }

    @Test
    fun `TC-ENG-4 a check is skipped when anything runs, and leaves no lock behind`() = runTest {
        val gate = EngineGate()
        assertThat(gate.exclusiveOrSkip { "ran" }).isEqualTo("ran")
        for (busy in listOf<suspend (suspend () -> Unit) -> Unit>({ gate.details(it) }, { gate.download(it) })) {
            val open = CompletableDeferred<Unit>()
            launch { busy { open.await() } }
            runCurrent()
            assertThat(gate.exclusiveOrSkip { "ran" }).isNull()
            open.complete(Unit)
            runCurrent()
            assertThat(gate.exclusiveOrSkip { "ran" }).isEqualTo("ran")
        }
        runCatching { gate.exclusiveOrSkip { error("broken") } }
        assertThat(gate.exclusiveOrSkip { "ran" }).isEqualTo("ran")
    }
}
