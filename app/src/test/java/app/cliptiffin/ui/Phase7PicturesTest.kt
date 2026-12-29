package app.cliptiffin.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.cliptiffin.Look
import app.cliptiffin.core.Platform
import app.cliptiffin.fakes.FakePlayer
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.player.PlayerActions
import app.cliptiffin.ui.player.PlayerScreen
import app.cliptiffin.ui.player.PlayerUiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The screens of phase 7. The player is always dark, so one look at normal size is enough. */
@RunWith(RobolectricTestRunner::class)
class Phase7PicturesTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val looks = listOf(Look.LIGHT, Look.LARGE_TEXT, Look.RTL)
    private val row = Samples.ridge

    private fun player(name: String, state: PlayerUiState, looks: List<Look> = this.looks) = compose.matchesLooks(name, looks) {
        PlayerScreen(state, FakePlayer(lengthMs = 754_000).apply { showing(at = 478_000) }, PlayerActions(onText = {}))
    }

    @Test
    fun `TC-UI-1 player, paused`() = player("player", PlayerUiState.Ready(row, isVideo = true, hasTranscript = true))

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 player on its side`() = player("player-landscape", PlayerUiState.Ready(row, isVideo = true, hasTranscript = false), listOf(Look.LIGHT, Look.LARGE_TEXT))

    @Test
    fun `TC-UI-1 player with sound only`() = player("player-sound", PlayerUiState.Ready(row, isVideo = false, hasTranscript = false), listOf(Look.LIGHT, Look.LARGE_TEXT))

    @Test
    fun `TC-UI-1 player, the file is gone`() = player("player-gone", PlayerUiState.FileGone(row), listOf(Look.LIGHT))

    @Test
    fun `TC-UI-1 player, the file is damaged`() = player("player-damaged", PlayerUiState.CantPlay(row.copy(platform = Platform.FACEBOOK)), listOf(Look.LIGHT, Look.LARGE_TEXT))
}
