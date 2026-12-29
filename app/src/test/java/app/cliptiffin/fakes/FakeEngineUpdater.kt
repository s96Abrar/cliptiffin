package app.cliptiffin.fakes

import app.cliptiffin.core.Outcome
import app.cliptiffin.engine.EngineStatus
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.engine.EngineUpdater
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow

class FakeEngineUpdater(
    var ready: Outcome<Unit> = Outcome.Ok(Unit),
    var result: EngineUpdateResult = EngineUpdateResult.UpToDate,
) : EngineUpdater {
    override val status = MutableStateFlow(EngineStatus("2026.12.12", 1, lastCheckOk = true, updating = false))
    val calls = CopyOnWriteArrayList<String>()

    /** Runs inside update; it may suspend. */
    var onUpdate: suspend () -> Unit = {}

    override suspend fun ensureReady(): Outcome<Unit> {
        calls += "ensureReady"
        return ready
    }

    override suspend fun update(force: Boolean): EngineUpdateResult {
        calls += "update($force)"
        onUpdate()
        return result
    }
}
