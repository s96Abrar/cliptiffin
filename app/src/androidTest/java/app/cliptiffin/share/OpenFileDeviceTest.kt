package app.cliptiffin.share

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import android.os.Process
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.MainActivity
import app.cliptiffin.R
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.WatchState
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.sampleBytes
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.stored
import app.cliptiffin.testing.until
import app.cliptiffin.testing.wait
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** "Play" with a player that is really another app: [OtherAppActivity], with a user id of its own. */
@RunWith(AndroidJUnit4::class)
class OpenFileDeviceTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val testApp = InstrumentationRegistry.getInstrumentation().context.packageName
    private val container get() = clean.app.container

    /** "Play" as the screens do it, only with [OtherAppActivity] chosen in Android's own question. */
    private suspend fun play(clipId: Long, soundOnly: Boolean = false, other: Uri? = null): Bundle {
        val answers = ArrayBlockingQueue<Bundle>(1)
        val reply = Messenger(Handler(Looper.getMainLooper()) { answers.offer(it.data) })
        withContext(Dispatchers.Main) {
            container.playFile.play(clipId, soundOnly) { intent ->
                assertThat(intent.extras).isNull()                      // what the test adds below is its own
                val chosen = Intent(intent).setComponent(ComponentName(testApp, OtherAppActivity::class.java.name))
                    .putExtra(OtherAppActivity.REPLY, reply)
                    .putExtra(OtherAppActivity.OTHER, other)
                clean.app.startSafely(chosen)
            }
        }
        return checkNotNull(answers.poll(30, TimeUnit.SECONDS)) { "The other app never answered" }
    }

    @Test
    fun TC_PLY_1_the_player_may_read_this_one_file_and_no_more() = runTest {
        val video = clean.sampleBytes("sample-whole.mp4")
        val sound = clean.sampleBytes("sample-audio.m4a")
        for (inGallery in listOf(false, true)) {
            val where = if (inGallery) "gallery" else "private"
            val first = clean.stored(video, MediaKind.VIDEO, inGallery, if (inGallery) "aaaaaaaaaa1" else "aaaaaaaaaa2")
            val second = clean.stored(sound, MediaKind.AUDIO, inGallery, if (inGallery) "aaaaaaaaaa3" else "aaaaaaaaaa4")
            try {
                val hidden = OpenFile(container.shareOut).intent(container.database.media().allOfClip(second).single())!!.data
                val got = play(first, other = hidden)
                assertWithMessage(where).that(got.getInt("uid")).isNotEqualTo(Process.myUid())
                assertWithMessage(where).that(got.getString("action")).isEqualTo(Intent.ACTION_VIEW)
                assertWithMessage(where).that(got.getString("type")).isEqualTo("video/mp4")
                assertWithMessage(where).that(got.getString("read")).isEqualTo(video.size.toString())
                assertWithMessage(where).that(got.getString("write")).isNotEqualTo("open")
                assertWithMessage(where).that(got.getString("readOther")).isIn(if (inGallery) listOf("refused", "FileNotFoundException") else listOf("refused"))

                val audio = play(second, soundOnly = true)
                assertWithMessage(where).that(audio.getString("type")).isEqualTo("audio/mp4")
                assertWithMessage(where).that(audio.getString("read")).isEqualTo(sound.size.toString())
            } finally {
                for (clip in listOf(first, second)) for (file in container.database.media().allOfClip(clip)) {
                    (if (inGallery) container.gallery else container.privateFiles).delete(file.uri)
                }
            }
        }
    }

    @Test
    fun TC_PLY_3_a_missing_file_says_so_and_offers_it_again() = runTest {
        val media = container.database.media()
        val clip = clean.stored(clean.sampleBytes("sample-whole.mp4"))
        container.privateFiles.delete(media.allOfClip(clip).single().uri)
        // As "Play" in a notification opens it, through the door that isn't exported.
        ActivityScenario.launch<MainActivity>(MainActivity.playing(clean.app, clip, soundOnly = false)).use {
            compose.wait(hasText(clean.app.getString(R.string.file_gone)))
            compose.wait(hasText(clean.app.getString(R.string.file_get_again)) and hasClickAction())
            savePhoneScreenshot("player-2-gone")
        }
        assertThat(media.allOfClip(clip)).isEmpty()
    }

    @Test
    fun TC_PLY_4_back_from_the_player_the_clip_page_asks() = runTest {
        val clip = clean.stored(clean.sampleBytes("sample-whole.mp4"))
        ActivityScenario.launch<MainActivity>(MainActivity.openingClip(clean.app, clip)).use { phone ->
            val play = hasText(clean.app.getString(R.string.action_play)) and hasClickAction()
            compose.waitUntil(15_000) { compose.onAllNodes(play).fetchSemanticsNodes().isNotEmpty() }
            savePhoneScreenshot("player-1-clip")
            assertThat(play(clip).getString("action")).isEqualTo(Intent.ACTION_VIEW)
            assertThat(container.clipRepository.clip(clip).first()!!.row.watchState).isEqualTo(WatchState.WATCHING)
            // Nobody waits twenty seconds here: the clip was opened a minute earlier.
            container.settingsRepository.update { it.copy(pendingFinish = it.pendingFinish!!.copy(openedAt = container.clock.now() - 60_000)) }
            // The stand-in is see-through, so the app was never quite gone. A real player covers it.
            phone.moveToState(Lifecycle.State.CREATED)
            phone.moveToState(Lifecycle.State.RESUMED)
            compose.wait(hasText(clean.app.getString(R.string.finished_title)))
            savePhoneScreenshot("player-3-question")
            compose.onNode(hasText(clean.app.getString(R.string.finished_yes)) and hasClickAction()).performClick()
            clean.until("Watched") { container.clipRepository.clip(clip).first()!!.row.watchState.takeIf { it == WatchState.WATCHED } }
            Unit
        }
    }
}
