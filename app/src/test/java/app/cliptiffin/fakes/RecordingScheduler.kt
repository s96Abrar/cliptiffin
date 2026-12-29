package app.cliptiffin.fakes

import app.cliptiffin.jobs.QueueScheduler
import java.util.concurrent.atomic.AtomicInteger

/** Counts the calls to schedule(). Safe to call from several threads. */
class RecordingQueueScheduler : QueueScheduler {
    val calls = AtomicInteger()

    override suspend fun schedule() {
        calls.incrementAndGet()
    }
}

/** Counts the calls to DetailsScheduler.schedule(). */
class RecordingScheduler : app.cliptiffin.data.DetailsScheduler {
    val calls = AtomicInteger()

    override fun schedule() {
        calls.incrementAndGet()
    }
}
