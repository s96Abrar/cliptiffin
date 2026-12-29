package app.cliptiffin.ui.player

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.MainActivity
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.WatchState
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.sampleBytes
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.stored
import app.cliptiffin.testing.until
import app.cliptiffin.testing.wait
import app.cliptiffin.testing.waitGone
import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real player over a real file. It opens as "Play" in a notification opens it, through the door that isn't exported. */
@RunWith(AndroidJUnit4::class)
class PlayerDeviceTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val play = hasContentDescription("Play") and hasClickAction()
    private val pause = hasContentDescription("Pause") and hasClickAction()
    private val slider = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

    private fun open(clip: Long, soundOnly: Boolean = false) = ActivityScenario.launch<MainActivity>(MainActivity.playing(clean.app, clip, soundOnly))
    private fun position() = compose.onNode(slider).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current.toLong()
    private suspend fun row(clip: Long) = clean.app.container.clipRepository.clip(clip).first()!!.row
    private suspend fun long() = clean.stored(clean.sampleBytes("sample-long.mp4"))

    private fun has(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun tapBesideTheButtons() = compose.onRoot().performTouchInput { click(center.copy(y = height * 0.25f)) }

    /** It plays. The controls hide after three seconds, on a slow phone before anyone looked; a tap brings them back. */
    private fun playing() = compose.waitUntil(15_000) {
        has(pause) || false.also { if (has(slider).not() && has(play).not()) tapBesideTheButtons() }
    }

    /** Tries again when the controls go away between the look and the tap. */
    private fun pauseIt() = compose.waitUntil(15_000) {
        has(play) || false.also { if (has(pause)) runCatching { compose.onNode(pause).performClick() } else tapBesideTheButtons() }
    }

    /**
     * Leaves the player before the test ends. Otherwise the screen is still there when the test rule stops its clock, and the
     * last work of the screen runs on the test's thread, where the player can't be used. In the app it is always the main one.
     */
    private fun close() {
        compose.onNode(hasContentDescription("Close") and hasClickAction()).performClick()
        compose.waitGone(slider)
    }

    @Test
    fun TC_PLY_1_goes_on_at_the_same_place() = runTest(timeout = 3.minutes) {
        val clip = long()
        clean.app.container.clipRepository.setPosition(clip, 10_000)
        open(clip).use { phone ->
            playing()
            // Saved every five seconds: this is all that is left when Android kills the app.
            clean.until("a saved position") { row(clip).positionMs.takeIf { it > 12_000 } }
            pauseIt()
            savePhoneScreenshot("player-1-upright")
            val stopped = position()
            assertThat(stopped).isAtLeast(12_000)

            phone.recreate()                                            // what turning the phone does
            compose.wait(play)
            assertThat(abs(position() - stopped)).isAtMost(2_000)

            phone.moveToState(Lifecycle.State.CREATED)
            clean.until("the position on leaving") { row(clip).positionMs.takeIf { abs(it - stopped) <= 2_000 } }
            phone.moveToState(Lifecycle.State.RESUMED)
            compose.wait(play)
            compose.wait(slider)
            assertThat(abs(position() - stopped)).isAtMost(2_000)

            compose.onNode(hasContentDescription("Close") and hasClickAction()).performClick()
            compose.waitGone(slider)
            assertThat(abs(row(clip).positionMs - stopped)).isAtMost(2_000)
        }
    }

    @Test
    fun TC_PLY_2_a_missing_and_a_damaged_file() = runTest(timeout = 3.minutes) {
        val media = clean.app.container.database.media()
        val damaged = clean.stored(ByteArray(20_000) { (it * 31).toByte() }, key = "aaaaaaaaaa1")
        open(damaged).use {
            compose.wait(hasText("Couldn’t play this file"))
            compose.wait(hasText("Watch in YouTube"))
            savePhoneScreenshot("player-2-damaged")
        }
        assertThat(media.allOfClip(damaged)).hasSize(1)

        val missing = clean.stored(clean.sampleBytes("sample-whole.mp4"), key = "aaaaaaaaaa2")
        clean.app.container.privateFiles.delete(media.allOfClip(missing).single().uri)
        open(missing).use {
            compose.wait(hasText("This file is gone"))
            compose.wait(hasText("Get it again") and hasClickAction())
            savePhoneScreenshot("player-3-gone")
        }
        assertThat(media.allOfClip(missing)).isEmpty()
    }

    @Test
    fun TC_PLY_3_watching_then_watched_then_undo() = runTest(timeout = 3.minutes) {
        val clip = long()
        open(clip).use {
            playing()
            assertThat(row(clip).watchState).isEqualTo(WatchState.NOT_WATCHED)
            clean.until("Watching") { row(clip).watchState.takeIf { it == WatchState.WATCHING } }
            pauseIt()
            compose.onNode(slider).performSemanticsAction(SemanticsActions.SetProgress) { it(27_500f) }
            compose.waitUntil(10_000) { position() >= 27_000 }
            compose.onNode(play).performClick()
            clean.until("Watched") { row(clip).watchState.takeIf { it == WatchState.WATCHED } }
            // At its end it pauses by itself, and then the controls are there.
            compose.wait(play)
            compose.onNode(hasContentDescription("Close") and hasClickAction()).performClick()
            compose.wait(hasText("Marked as watched"))
            savePhoneScreenshot("player-4-watched")
            compose.onNode(hasText("Undo") and hasClickAction()).performClick()
            clean.until("Undo") { row(clip).watchState.takeIf { it == WatchState.WATCHING } }
        }
        // It played to its end, so the next time it starts at the beginning.
        assertThat(row(clip).positionMs).isEqualTo(0)
    }

    @Test
    fun TC_PLY_4_sound_only_plays_without_any_network() = runTest(timeout = 3.minutes) {
        val clip = clean.stored(clean.sampleBytes("sample-long.mp4"), MediaKind.AUDIO)
        val network = clean.app.container.network.state
        try {
            network("disable")
            clean.until("no network") { network.value.takeIf { it == NetworkState.OFFLINE } }
            open(clip, soundOnly = true).use {
                compose.wait(pause)
                clean.until("played") { row(clip).watchState.takeIf { it == WatchState.WATCHING } }
                compose.waitUntil(10_000) { position() >= 4_000 }       // the slider moves while it plays
                savePhoneScreenshot("player-5-sound")
                compose.onNode(pause).performClick()                    // these controls never hide
                compose.wait(play)
                assertThat(position()).isAtLeast(4_000)
                close()
            }
        } finally {
            network("enable")
            clean.until("the network again") { network.value.takeIf { it != NetworkState.OFFLINE } }
        }
    }

    private fun network(does: String) = listOf("wifi", "data").forEach {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("svc $it $does").close()
    }

    @Test
    fun another_app_that_takes_the_sound_pauses_it() = runTest(timeout = 3.minutes) {
        val clip = long()
        val sound = clean.app.getSystemService(AudioManager::class.java)
        val music = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener { }.build()
        open(clip).use {
            playing()
            assertThat(sound.requestAudioFocus(music)).isEqualTo(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            try {
                compose.wait(play)
            } finally {
                sound.abandonAudioFocusRequest(music)
            }
            close()
        }
    }
}
