package app.cliptiffin.jobs

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.MainActivity
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.ui.components.Messages
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class AndroidQueueNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val notifier = AndroidQueueNotifier(app)
    private val item = DownloadItem(
        jobId = 7, clipId = 3, clipTitle = TITLE, thumbPath = null, platform = Platform.YOUTUBE, type = JobType.VIDEO, state = JobState.RUNNING,
        stage = JobStage.DOWNLOADING, quality = null, waitingForWifi = false, error = null, updatedAt = 0,
    )

    @Before
    fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun shown(): List<Notification> = manager.activeNotifications.map { it.notification }
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private fun target(intent: PendingIntent) = shadowOf(intent).savedIntent

    @Test
    fun `progress as in the brief`() {
        val shown = notifier.foregroundInfo(item, 62, 2).notification
        assertThat(listOf(shown.title, shown.text, shown.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))).containsExactly("Getting the video", TITLE, "62%, 2 more waiting").inOrder()
        assertThat(shown.channelId).isEqualTo(AndroidQueueNotifier.PROGRESS)
        assertThat(manager.getNotificationChannel(AndroidQueueNotifier.PROGRESS).importance).isEqualTo(NotificationManager.IMPORTANCE_LOW)
        assertThat(shown.actions.single().title).isEqualTo("Cancel")
        val cancel = shadowOf(shown.actions.single().actionIntent)
        assertThat(cancel.isImmutable).isTrue()
        assertThat(cancel.savedIntent.component!!.className).isEqualTo(CancelDownloadReceiver::class.java.name)
        assertThat(cancel.savedIntent.extras!!.keySet()).hasSize(1)

        val preparing = notifier.foregroundInfo(null, null, 0).notification
        assertThat(listOf(preparing.title, preparing.text, preparing.actions)).containsExactly("Getting ready", null, null).inOrder()
    }

    @Test
    fun `a locked screen never has the title, and every intent is immutable`() {
        notifier.progress(item, 10, 0)
        notifier.finished(3, TITLE, JobType.VIDEO, offerShare = false)
        notifier.finished(4, TITLE, JobType.AUDIO, offerShare = false)
        notifier.failed(5, TITLE, Platform.FACEBOOK, AppError(ErrorCode.PRIVATE_OR_REMOVED))

        assertThat(shown()).hasSize(5)                                  // with the one above the two finished
        for (one in shown()) {
            assertWithMessage(one.title!!).that(one.visibility).isEqualTo(Notification.VISIBILITY_PRIVATE)
            val public = one.publicVersion
            assertThat(public.extras.keySet().map { "${public.extras.get(it)}" }.filter { TITLE in it }).isEmpty()
            assertThat(shadowOf(one.contentIntent).isImmutable).isTrue()
            val inside = target(one.contentIntent)
            assertThat(inside.component!!.className).isEqualTo(MainActivity::class.java.name)
            assertThat(inside.toUri(0)).doesNotContain("Secret")
        }
        assertThat(shown().first { it.channelId == AndroidQueueNotifier.PROGRESS }.publicVersion.title).isEqualTo("Download in progress")
    }

    @Test
    fun `a finished one opens its clip, a failed one the list, with the site in its title`() {
        notifier.finished(3, TITLE, JobType.VIDEO, offerShare = false)
        val ready = shown().single()
        assertThat(listOf(ready.title, ready.text)).containsExactly("Video ready", TITLE).inOrder()
        assertThat(target(ready.contentIntent).filterEquals(MainActivity.openingClip(app, 3))).isTrue()

        manager.cancelAll()
        notifier.failed(3, TITLE, Platform.YOUTUBE, AppError(ErrorCode.BOT_CHECK))
        val failed = shown().single()
        assertThat(failed.title).isEqualTo("YouTube is slowing us down")
        assertThat(target(failed.contentIntent).filterEquals(MainActivity.openingDownloads(app))).isTrue()
    }

    @Test
    fun `TC-JOB-13 without permission nothing is shown and nothing breaks`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.progress(item, 10, 0)
        notifier.finished(3, TITLE, JobType.VIDEO, offerShare = false)
        assertThat(shown()).isEmpty()
        notifier.clearProgress()
    }

    @Test
    fun `on the screen it is a message, else a notification`() {
        val inFront = MutableStateFlow(true)
        val messages = Messages(FakeClock(), TestScope()) { it }
        val news = DownloadNews(messages, notifier, inFront) { app.getString(it) }
        val done = JobEnd(7, 3, TITLE, Platform.YOUTUBE, JobType.VIDEO, thenShare = false, lower = LowerQuality(VideoQuality.BEST, VideoQuality.P480))

        news.tell(done)
        assertThat(messages.current.value!!.words.map { it.text(app.resources) }).containsExactly("Video ready", "1080p isn’t available. Got 480p instead.").inOrder()
        assertThat(shown()).isEmpty()

        inFront.value = false
        news.tell(done)
        assertThat(shown().single().title).isEqualTo("Video ready")
    }

    private companion object {
        const val TITLE = "Secret holiday"
    }
}
