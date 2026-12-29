package app.cliptiffin.jobs

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.MainActivity
import app.cliptiffin.R
import app.cliptiffin.core.AppError
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.Ready
import app.cliptiffin.ui.theme.texts
import java.text.NumberFormat
import kotlinx.coroutines.launch

/**
 * A clip's title is only in the private version of a notification; the public one, for a locked screen, never has it.
 * Every PendingIntent is immutable and holds a number at most.
 */
class AndroidQueueNotifier(private val context: Context) : QueueNotifier {
    private val manager = NotificationManagerCompat.from(context)
    private val channels by lazy {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(PROGRESS, R.string.notif_ch_progress, NotificationManager.IMPORTANCE_LOW),
                channel(READY, R.string.notif_ch_ready, NotificationManager.IMPORTANCE_DEFAULT),
                channel(ATTENTION, R.string.notif_ch_attention, NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    override fun foregroundInfo(running: DownloadItem?, percent: Int?, waiting: Int) =
        ForegroundInfo(PROGRESS_ID, working(running, percent, waiting), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    override fun progress(running: DownloadItem?, percent: Int?, waiting: Int) = post(null, PROGRESS_ID, working(running, percent, waiting))

    override fun clearProgress() = manager.cancel(PROGRESS_ID)

    override fun finished(clipId: Long, title: String?, type: JobType, offerShare: Boolean) {
        val ready = when (type) {
            JobType.VIDEO -> R.string.snack_ready_video
            JobType.AUDIO -> R.string.snack_ready_audio
            JobType.TRANSCRIPT -> R.string.snack_ready_text
        }
        val code = clipId.toInt()
        val share = context.getString(R.string.action_share) to open(code, MainActivity.sharing(context, clipId, type))
        val use = if (type == JobType.TRANSCRIPT) {
            context.getString(R.string.action_read) to open(code, MainActivity.reading(context, clipId))
        } else {
            context.getString(R.string.action_play) to open(code, MainActivity.playing(context, clipId, soundOnly = type == JobType.AUDIO))
        }
        val buttons = when {
            !(if (type == JobType.TRANSCRIPT) Ready.TEXT else Ready.WATCH_AND_SHARE) -> emptyList()
            offerShare -> listOf(share, use)                            // the owner asked for this file to share it
            else -> listOf(use, share)
        }
        ended(READY, R.plurals.notif_ready_n, clipId, context.getString(ready), title, open(code, MainActivity.openingClip(context, clipId)), buttons)
    }

    override fun opened(clipId: Long) {
        manager.cancel(READY, clipId.toInt())
        val others = context.getSystemService(NotificationManager::class.java).activeNotifications.count { it.tag == READY && it.id != clipId.toInt() && it.id != SUMMARY_ID }
        if (others == 0) manager.cancel(READY, SUMMARY_ID)
    }

    override fun failed(clipId: Long, title: String?, platform: Platform, error: AppError) {
        val site = context.getString(if (platform == Platform.YOUTUBE) R.string.site_youtube else R.string.site_facebook)
        ended(ATTENTION, R.plurals.notif_attention_n, clipId, context.getString(error.code.texts().title, site), title, openDownloads())
    }

    private fun working(running: DownloadItem?, percent: Int?, waiting: Int): Notification {
        val title = when (running?.type) {
            JobType.VIDEO -> R.string.notif_video_title
            JobType.AUDIO -> R.string.notif_audio_title
            JobType.TRANSCRIPT -> R.string.notif_text_title
            null -> R.string.notif_preparing
        }
        val more = if (waiting > 0) context.resources.getQuantityString(R.plurals.notif_more_waiting, waiting, waiting) else null
        val part = percent?.let { NumberFormat.getPercentInstance(context.resources.configuration.locales[0]).format(it / 100.0) }
        return base(PROGRESS, context.getString(title), running?.clipTitle, openDownloads(), context.getString(R.string.notif_lockscreen))
            .setSubText(listOfNotNull(part, more).joinToString(", ").ifEmpty { null })
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply { if (running != null) addAction(0, context.getString(R.string.action_cancel), CancelDownloadReceiver.intent(context, running.jobId)) }
            .build()
    }

    /** One per clip, and one above them all as soon as there are two. */
    private fun ended(channel: String, @PluralsRes many: Int, clipId: Long, words: String, title: String?, tap: PendingIntent, buttons: List<Pair<String, PendingIntent>> = emptyList()) {
        fun count(n: Int) = context.resources.getQuantityString(many, n, n)
        val one = base(channel, words, title, tap, count(1)).setGroup(channel).setAutoCancel(true)
        // Only here, not in the public version: a locked phone that hides the title hides the buttons too.
        buttons.forEach { (name, does) -> one.addAction(0, name, does) }
        post(channel, clipId.toInt(), one.build())
        val others = context.getSystemService(NotificationManager::class.java).activeNotifications.count { it.tag == channel && it.id != clipId.toInt() && it.id != SUMMARY_ID }
        if (others == 0) return
        val all = count(others + 1)
        post(channel, SUMMARY_ID, base(channel, all, null, openDownloads(), all).setGroup(channel).setGroupSummary(true).setAutoCancel(true).build())
    }

    private fun base(channel: String, words: String, title: String?, tap: PendingIntent, onLockScreen: String): NotificationCompat.Builder {
        channels
        return plain(channel, words)
            .setContentText(title?.ifBlank { null })
            .setContentIntent(tap)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(plain(channel, onLockScreen).build())
    }

    /** [code] tells two clips apart: Android compares it and the intent's action, but not the extras. */
    private fun open(code: Int, intent: Intent) = PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun openDownloads() = open(0, MainActivity.openingDownloads(context))

    private fun plain(channel: String, words: String) = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification).setContentTitle(words)

    private fun post(tag: String?, id: Int, notification: Notification) {
        val asks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (asks && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        manager.notify(tag, id, notification)
    }

    private fun channel(id: String, @StringRes name: Int, importance: Int) = NotificationChannel(id, context.getString(name), importance)

    companion object {
        const val PROGRESS = "progress"
        const val READY = "ready"
        const val ATTENTION = "attention"
        const val PROGRESS_ID = 1
        /** No clip has the number 0. */
        private const val SUMMARY_ID = 0
    }
}

/** "Cancel" in the notification. Not exported: only the app itself can send it. */
class CancelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val jobId = intent.getLongExtra(JOB, 0)
        val container = (context.applicationContext as ClipTiffinApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                container.jobRepository.cancel(jobId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val JOB = "job"

        fun intent(context: Context, jobId: Long): PendingIntent = PendingIntent.getBroadcast(
            context, jobId.toInt(), Intent(context, CancelDownloadReceiver::class.java).putExtra(JOB, jobId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
