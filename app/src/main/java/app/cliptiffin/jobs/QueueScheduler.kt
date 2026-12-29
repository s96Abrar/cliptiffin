package app.cliptiffin.jobs

/** The only code that enqueues queue work (TRD section 7.1). */
interface QueueScheduler {
    suspend fun schedule()
}
