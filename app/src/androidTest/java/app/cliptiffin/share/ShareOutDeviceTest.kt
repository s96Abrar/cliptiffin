package app.cliptiffin.share

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import android.os.Process
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.MainActivity
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.sampleBytes
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.stored
import app.cliptiffin.testing.wait
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** TC-SHR-1: another app, with another user id, gets the one thing that was shared and nothing beside it. */
@RunWith(AndroidJUnit4::class)
class ShareOutDeviceTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val testApp = InstrumentationRegistry.getInstrumentation().context.packageName

    /** Exactly what the phone's menu would start, only with [OtherAppActivity] chosen in it. */
    private suspend fun give(clipId: Long, kind: ShareKind, other: Uri? = null): Bundle {
        val clip = clean.app.container.clipRepository.clip(clipId).first()!!
        val menu = (clean.app.container.shareOut.intent(clip, kind, null) as Outcome.Ok).value
        assertThat(menu.action).isEqualTo(Intent.ACTION_CHOOSER)
        val answers = ArrayBlockingQueue<Bundle>(1)
        val reply = Messenger(Handler(Looper.getMainLooper()) { answers.offer(it.data) })
        val send = Intent(IntentCompat.getParcelableExtra(menu, Intent.EXTRA_INTENT, Intent::class.java)!!)
            .setComponent(ComponentName(testApp, OtherAppActivity::class.java.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(OtherAppActivity.REPLY, reply)
            .putExtra(OtherAppActivity.OTHER, other)
        clean.app.startActivity(send)
        return checkNotNull(answers.poll(30, TimeUnit.SECONDS)) { "The other app never answered" }
    }

    /** The address [kind] of [clipId] would be shared under. */
    private suspend fun address(clipId: Long, kind: ShareKind): Uri {
        val clip = clean.app.container.clipRepository.clip(clipId).first()!!
        val menu = (clean.app.container.shareOut.intent(clip, kind, null) as Outcome.Ok).value
        return menu.clipData!!.getItemAt(0).uri
    }

    @Test
    fun TC_SHR_1_one_file_to_read_and_nothing_else() = runTest {
        val video = clean.sampleBytes("sample-whole.mp4")
        val sound = clean.sampleBytes("sample-audio.m4a")
        for (inGallery in listOf(false, true)) {
            val where = if (inGallery) "gallery" else "private"
            val first = clean.stored(video, MediaKind.VIDEO, inGallery, if (inGallery) "aaaaaaaaaa1" else "aaaaaaaaaa2")
            val second = clean.stored(sound, MediaKind.AUDIO, inGallery, if (inGallery) "aaaaaaaaaa3" else "aaaaaaaaaa4")
            try {
                val got = give(first, ShareKind.VIDEO, other = address(second, ShareKind.AUDIO))
                assertWithMessage(where).that(got.getInt("uid")).isNotEqualTo(Process.myUid())
                assertWithMessage(where).that(got.getString("type")).isEqualTo("video/mp4")
                assertWithMessage(where).that(got.getString("text")).isNull()
                assertWithMessage(where).that(got.getString("read")).isEqualTo(video.size.toString())
                assertWithMessage(where).that(got.getString("write")).isNotEqualTo("open")
                // The gallery can also answer that there is no such file for an app that may not see it.
                assertWithMessage(where).that(got.getString("readOther")).isIn(if (inGallery) listOf("refused", "FileNotFoundException") else listOf("refused"))

                val audio = give(second, ShareKind.AUDIO)
                assertWithMessage(where).that(audio.getString("type")).isEqualTo("audio/mp4")
                assertWithMessage(where).that(audio.getString("read")).isEqualTo(sound.size.toString())
            } finally {
                val container = clean.app.container
                for (clip in listOf(first, second)) for (file in container.database.media().allOfClip(clip)) {
                    (if (inGallery) container.gallery else container.privateFiles).delete(file.uri)
                }
            }
        }
    }

    @Test
    fun TC_SHR_1_a_link_is_a_text_without_any_file() = runTest {
        val clip = clean.stored(clean.sampleBytes("sample-audio.m4a"), MediaKind.AUDIO, title = "How to soak rice")
        // Guessed, and not shared: the FileProvider must refuse it although the folder is one of its two.
        val guess = "content://${ShareOut.authority(clean.app)}/media/How%20to%20soak%20rice%20aaaaaaaaaaa.m4a".toUri()
        val got = give(clip, ShareKind.LINK, other = guess)
        assertThat(got.getString("type")).isEqualTo("text/plain")
        assertThat(got.getString("text")).isEqualTo("How to soak rice\nhttps://www.youtube.com/watch?v=aaaaaaaaaaa")
        assertThat(got.getString("read")).isNull()
        assertThat(got.getString("readOther")).isEqualTo("refused")
    }

    /** What "Share" in a notification opens, also after the process was killed: everything it needs is in the intent. */
    @Test
    fun TC_SHR_5_share_from_a_notification_opens_with_that_kind() = runTest {
        val clip = clean.stored(clean.sampleBytes("sample-whole.mp4"))
        ActivityScenario.launch<MainActivity>(MainActivity.sharing(clean.app, clip, JobType.VIDEO)).use {
            compose.wait(hasText("Sends the video file", substring = true))
            compose.onNode(hasText("Video") and isSelectable()).assertIsSelected()
            compose.wait(hasText("More") and hasClickAction())
            savePhoneScreenshot("share-6-video")
        }
    }
}
