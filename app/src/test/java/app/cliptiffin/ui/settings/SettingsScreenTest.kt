package app.cliptiffin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Settings
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.transcript.TranscriptLanguages
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-09: the rows, their second lines, the sheets and the engine's row. */
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val calls = mutableListOf<String>()
    private val languages = listOf("en", "bn")
    private val actions = SettingsActions(
        onQuality = { p, q -> calls += "quality $p $q" },
        onWifiOnly = { calls += "wifi $it" },
        onGallery = { calls += "gallery $it" },
        onLanguage = { calls += "language $it" },
        onGroq = { calls += "groq" },
        onGroqOff = { calls += "groq off" },
        onStorage = { calls += "storage" },
        onTheme = { calls += "theme $it" },
        onCheckNow = { calls += "check now" },
        onAutoUpdate = { calls += "auto $it" },
        onHowTo = { calls += "how to" },
    )

    private var state by mutableStateOf<SettingsUiState?>(null)

    private fun engine(
        version: String? = "2026.12.12", checkedAt: Long? = 1_700_000_000_000, check: EngineCheck? = null, cannotStart: Boolean = false,
    ) = EngineUiState(version, checkedAt, check, cannotStart)

    private fun show(
        settings: Settings = Settings(), engine: EngineUiState = engine(), groq: Boolean = false,
    ) {
        state = SettingsUiState(settings, engine, groqOn = groq, usage = StorageUsage(240_000_000, 21_000_000, 9_000_000_000))
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                SettingsScreen(PaddingValues(), "0.4.0 (42)", state, LibraryFileUiState(), languages, actions)
            }
        }
    }

    private fun clickable(text: String) = compose.onNode(hasText(text) and hasClickAction())

    /** A row below the fold: the page scrolls to it first. */
    private fun shown(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    // --- TC-SET-1: each sheet and each switch ---

    @Test
    fun `TC-SET-1 a quality is chosen in its sheet, which then closes`() {
        show()
        compose.onNodeWithText(text(R.string.set_quality)).performClick()
        compose.onNodeWithText("720p", substring = false).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("quality YOUTUBE P720") }
        compose.onNodeWithText("Better", substring = false).assertDoesNotExist()
    }

    @Test
    fun `TC-SET-1 the Wi-Fi switch and the gallery switch give the new value`() {
        show()
        compose.onNodeWithText(text(R.string.set_wifi)).performClick()
        compose.onNodeWithText(text(R.string.set_gallery)).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("wifi false", "gallery false").inOrder() }
    }

    @Test
    fun `TC-SET-1 a language is chosen in its sheet, and Same as the video clears it`() {
        show(Settings(transcriptLanguage = "bn"))
        compose.onNodeWithText(text(R.string.set_language)).performClick()
        compose.onNodeWithText(text(R.string.set_language_auto), substring = false).assertIsDisplayed()
        compose.onNodeWithText(TranscriptLanguages.nameOf("en", Locale.getDefault()), substring = false).performClick()
        compose.onNodeWithText(text(R.string.set_language_auto), substring = false).assertDoesNotExist()
        compose.runOnIdle { assertThat(calls).containsExactly("language en") }
    }

    @Test
    fun `TC-SET-1 the theme is chosen in its sheet`() {
        show()
        compose.onNodeWithText(text(R.string.set_theme)).performClick()
        compose.onNodeWithText(text(R.string.theme_dark), substring = false).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("theme DARK") }
    }

    @Test
    fun `TC-SET-1 the chosen theme is selected in its sheet`() {
        show(Settings(theme = ThemeChoice.LIGHT))
        compose.onNodeWithText(text(R.string.set_theme)).performClick()
        compose.onNode(hasText(text(R.string.theme_light)) and isSelectable()).assertIsSelected()
        compose.onNode(hasText(text(R.string.theme_dark)) and isSelectable()).assertIsNotSelected()
    }

    @Test
    fun `TC-SET-1 the storage row opens storage`() {
        show()
        clickable(text(R.string.store_title)).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("storage") }
    }

    @Test
    fun `TC-SET-1 the engine's automatic update switch gives the new value`() {
        show()
        compose.onNodeWithText(text(R.string.set_engine_auto)).performScrollTo().performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("auto false") }
    }

    // --- TC-SET-5: the second line of each row ---

    @Test
    fun `TC-SET-5 the quality row names both sites, the default when none was chosen`() {
        show()
        compose.onNodeWithText("YouTube 720p, Facebook Better").assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the quality sheet selects the default when none was chosen`() {
        show()
        compose.onNodeWithText(text(R.string.set_quality)).performClick()
        compose.onNodeWithText("720p", substring = false).assertIsSelected()
        compose.onNodeWithText("Better", substring = false).assertIsSelected()
    }

    @Test
    fun `TC-SET-5 the quality row names the choices that were made`() {
        show(Settings(qualityYouTube = VideoQuality.BEST, qualityFacebook = VideoQuality.DATA_SAVER))
        compose.onNodeWithText("YouTube Best (1080p), Facebook Smaller").assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the language row says Same as the video`() {
        show()
        compose.onNodeWithText(text(R.string.set_language_auto), substring = false).assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the language row names the language kept`() {
        show(Settings(transcriptLanguage = "bn"))
        compose.onNodeWithText(TranscriptLanguages.nameOf("bn", Locale.getDefault()), substring = false).assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the Groq row says off without a code`() {
        show(groq = false)
        compose.onNodeWithText(text(R.string.set_groq_off)).assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the Groq row says on when a code is kept`() {
        show(groq = true)
        compose.onNodeWithText(text(R.string.set_groq_on)).assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 Groq off opens the explanation again`() {
        show(groq = false)
        clickable(text(R.string.set_groq)).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("groq") }
    }

    @Test
    fun `TC-SET-5 the storage row says how much is used`() {
        show()
        compose.onNodeWithText(text(R.string.set_storage_value, "261 MB")).assertIsDisplayed()
    }

    @Test
    fun `TC-SET-5 the engine says it is checking, without Check now`() {
        show(engine = engine(version = null, checkedAt = null))
        shown(text(R.string.set_engine_checking))
        compose.onNodeWithText(text(R.string.action_check_now)).assertDoesNotExist()
    }

    @Test
    fun `TC-SET-5 the engine says it is checking while it checks, without Check now`() {
        show(engine = engine(check = EngineCheck.CHECKING))
        shown(text(R.string.set_engine_checking))
        compose.onNodeWithText(text(R.string.action_check_now)).assertDoesNotExist()
    }

    @Test
    fun `TC-SET-5 the engine says it was updated, and Check now works`() {
        show(engine = engine(check = EngineCheck.UPDATED))
        compose.onNodeWithText(text(R.string.set_engine_updated, "2026.12.12")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_check_now)).performScrollTo().performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("check now") }
    }

    @Test
    fun `TC-SET-5 the engine says it is the latest, and has Check now`() {
        show(engine = engine(check = EngineCheck.LATEST))
        shown(text(R.string.set_engine_latest))
        shown(text(R.string.action_check_now))
    }

    @Test
    fun `TC-SET-5 a failed check says everything works as before`() {
        show(engine = engine(check = EngineCheck.FAILED))
        shown(text(R.string.set_engine_failed))
        shown(text(R.string.action_check_now))
    }

    @Test
    fun `TC-SET-5 an engine that cannot start says so, and has Check now`() {
        show(engine = engine(cannotStart = true, version = null))
        shown(text(R.string.err_engine_not_ready_title))
        shown(text(R.string.action_check_now))
    }

    @Test
    fun `TC-SET-5 an engine never checked says so`() {
        show(engine = engine(checkedAt = null))
        shown(text(R.string.set_engine_never))
        shown(text(R.string.action_check_now))
    }

    @Test
    fun `TC-SET-5 an engine checked earlier shows the date`() {
        show(engine = engine())
        compose.onNode(hasText("Checked", substring = true) and !hasClickAction()).performScrollTo().assertIsDisplayed()
        shown(text(R.string.action_check_now))
    }

    @Test
    fun `TC-SET-5 the engine's row says the version it has`() {
        show(engine = engine(version = "2026.12.12"))
        compose.onNodeWithText(text(R.string.set_app_version, "2026.12.12")).assertIsDisplayed()
    }

    // --- Groq on: turning it off asks first ---

    @Test
    fun `Groq on, turning it off asks, and only the question's button gives it off`() {
        show(groq = true)
        compose.onNodeWithText(text(R.string.set_groq_on)).performClick()
        compose.onNodeWithText(text(R.string.set_groq_turn_off)).performClick()
        compose.onNodeWithText(text(R.string.dlg_groq_off_title)).assertIsDisplayed()
        compose.runOnIdle { assertThat(calls).isEmpty() }
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        compose.runOnIdle { assertThat(calls).isEmpty() }
        compose.onNodeWithText(text(R.string.set_groq_on)).performClick()
        compose.onNodeWithText(text(R.string.set_groq_turn_off)).performClick()
        compose.onNodeWithText(text(R.string.dlg_groq_off_button), substring = false).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("groq off") }
    }

    @Test
    fun `Groq on, a new code is asked for again`() {
        show(groq = true)
        compose.onNodeWithText(text(R.string.set_groq_on)).performClick()
        compose.onNodeWithText(text(R.string.set_groq_replace)).performClick()
        compose.runOnIdle { assertThat(calls).containsExactly("groq") }
    }
}
