package app.cliptiffin.jobs

import app.cliptiffin.core.JobStage
import app.cliptiffin.engine.EngineProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

private const val SLOW_AFTER_MS = 20_000L

/** Jobs whose site has sent nothing new for 20 s ("Slow" of the brief). Saving the file isn't the site's fault. */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<Map<Long, EngineProgress>>.slowJobs(): Flow<Set<Long>> = transformLatest { progress ->
    emit(emptySet())
    val loading = progress.filterValues { it.stage != JobStage.FINISHING }.keys
    if (loading.isEmpty()) return@transformLatest
    delay(SLOW_AFTER_MS)
    emit(loading)
}.distinctUntilChanged()
