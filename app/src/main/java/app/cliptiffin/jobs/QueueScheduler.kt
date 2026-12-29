package app.cliptiffin.jobs

/** The only code that enqueues queue work (TRD section 7.1). */
fun interface QueueScheduler {
    suspend fun schedule()
}
