package app.cliptiffin.jobs

import androidx.work.ForegroundInfo
import app.cliptiffin.core.AppError
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform

/** What Android shows about downloads outside the app. TRD section 5, design brief section 8.8. */
interface QueueNotifier {
    /** [running] is null while the queue gets ready or pauses. [waiting] counts the jobs after it. */
    fun foregroundInfo(running: DownloadItem?, percent: Int?, waiting: Int): ForegroundInfo
    /** Changes the notification that [foregroundInfo] began. Only while the worker is in the foreground. */
    fun progress(running: DownloadItem?, percent: Int?, waiting: Int)
    /** Nothing may be left of it when the worker is over. */
    fun clearProgress()
    fun finished(clipId: Long, title: String?, type: JobType, offerShare: Boolean)
    /** The owner tapped a button of the finished one. Android only takes it away by itself for a tap on its words. */
    fun opened(clipId: Long)
    fun failed(clipId: Long, title: String?, platform: Platform, error: AppError)
}
