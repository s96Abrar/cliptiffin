package app.cliptiffin.jobs

/** Stops a running job. JobRunner implements it in phase 6; tests use a plain lambda. TRD section 5. */
fun interface JobCanceller {
    fun cancel(jobId: Long)
}
