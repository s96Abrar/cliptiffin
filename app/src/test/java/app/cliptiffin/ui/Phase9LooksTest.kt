package app.cliptiffin.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.data.LicencePart
import app.cliptiffin.data.Licences
import app.cliptiffin.ui.settings.LibraryFileUiState
import app.cliptiffin.ui.settings.LicenceScreen
import app.cliptiffin.ui.settings.LicencesScreen
import app.cliptiffin.ui.settings.SettingsActions
import app.cliptiffin.ui.settings.SettingsScreen
import app.cliptiffin.ui.settings.SettingsUiState
import app.cliptiffin.ui.settings.EngineUiState
import app.cliptiffin.ui.storage.StorageActions
import app.cliptiffin.ui.storage.StorageScreen
import app.cliptiffin.ui.storage.StorageUiState
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the pictures of phase 9 showed wrong, as facts a test can hold: colours, edges and places. */
@RunWith(RobolectricTestRunner::class)
class Phase9LooksTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int) = context.getString(id)

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private var dark by mutableStateOf(false)
    private var ink = Color.Unspecified

    @Test
    fun `TC-UI-1 the icons of the settings rows are ink, in light and in dark`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = dark, reducedMotion = true) {
                ink = MaterialTheme.colorScheme.onSurface
                SettingsScreen(PaddingValues(), "1", Samples.settings, LibraryFileUiState(), listOf("en"), SettingsActions())
            }
        }
        val rows = listOf(
            R.string.set_quality, R.string.set_wifi, R.string.set_gallery, R.string.set_language, R.string.set_groq, R.string.store_title,
            R.string.set_export, R.string.set_import, R.string.set_theme, R.string.set_engine_auto, R.string.set_howto, R.string.set_personal,
            R.string.set_source, R.string.set_licences,
        )
        for (isDark in listOf(false, true)) {
            dark = isDark
            for (row in rows) {
                val node = compose.onNodeWithText(text(row)).performScrollTo()
                val pixels = node.captureToImage().toPixelMap()
                val density = context.resources.displayMetrics.density
                val behind = pixels[(8 * density).toInt(), pixels.height / 2]
                fun far(a: Color) = abs(a.red - behind.red) + abs(a.green - behind.green) + abs(a.blue - behind.blue)
                // The strongest pixel where the icon stands.
                var strongest = behind
                for (x in (16 * density).toInt() until (40 * density).toInt()) // The middle only: at the rounded corners the capture shows what is behind the card.
                    for (y in pixels.height / 4 until pixels.height * 3 / 4) {
                    if (far(pixels[x, y]) > far(strongest)) strongest = pixels[x, y]
                }
                val off = abs(strongest.red - ink.red) + abs(strongest.green - ink.green) + abs(strongest.blue - ink.blue)
                assertWithMessage("${text(row)}, dark=$isDark: $strongest, ink is $ink").that(off).isLessThan(0.08f)
            }
        }
    }

    @Test
    fun `TC-UI-1 an empty storage page names no size and its words start under the title`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                StorageScreen(StorageUiState(usage = Samples.settings.usage, files = emptyList()), StorageActions())
            }
        }
        compose.onNodeWithText("2.0", substring = true).assertDoesNotExist()
        val title = compose.onNodeWithText(text(R.string.store_title)).getBoundsInRoot()
        val words = compose.onNodeWithText(text(R.string.store_empty_title), substring = true).getBoundsInRoot()
        assertThat(words.left).isEqualTo(title.left)
    }

    private val licences = Licences(context.assets, AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined))
    private val parts = listOf(
        LicencePart("One", "1", "MIT", emptyList(), "https://example.org"), LicencePart("Two", "2", "MIT", emptyList(), "https://example.org"),
    )

    /** The reader and the clip page have the arrow 4 dp from the edge. */
    private fun arrowStandsAtTheEdge() {
        val arrow = compose.onNodeWithContentDescription(text(R.string.a11y_back)).getBoundsInRoot()
        assertThat(arrow.left.value).isWithin(0.5f).of(4f)
        assertThat(arrow.right.value - arrow.left.value).isAtLeast(48f)
    }

    @Test
    fun `TC-UI-1 the back arrow of storage stands where the reader has it`() {
        compose.setContent { ClipTiffinTheme(reducedMotion = true) { StorageScreen(StorageUiState(), StorageActions()) } }
        arrowStandsAtTheEdge()
    }

    @Test
    fun `TC-UI-1 the back arrow of the licences stands where the reader has it, and their rows are one group`() {
        compose.setContent { ClipTiffinTheme(reducedMotion = true) { LicencesScreen(parts, {}, {}) } }
        arrowStandsAtTheEdge()
        val first = compose.onNodeWithText("One 1", substring = true).getBoundsInRoot()
        val second = compose.onNodeWithText("Two 2", substring = true).getBoundsInRoot()
        assertThat(second.top.value - first.bottom.value).isWithin(0.5f).of(2f)
    }

    @Test
    fun `TC-UI-1 the back arrow of one licence stands where the reader has it`() {
        compose.setContent { ClipTiffinTheme(reducedMotion = true) { LicenceScreen(parts[0], emptyList(), {}, {}) } }
        arrowStandsAtTheEdge()
    }

    @Test
    fun `TC-UI-1 while the engine is checked its indicator stands where the switches stand`() {
        compose.setContent {
            ClipTiffinTheme(reducedMotion = true) {
                SettingsScreen(PaddingValues(), "1", SettingsUiState(Samples.settings.settings, EngineUiState(), false, Samples.settings.usage), LibraryFileUiState(), listOf("en"), SettingsActions())
            }
        }
        val row = compose.onNode(isToggleable() and androidx.compose.ui.test.hasText(text(R.string.set_engine_auto))).performScrollTo()
        compose.onNodeWithText(text(R.string.set_engine_checking), useUnmergedTree = true).assertIsDisplayed()
        val switch = row.getBoundsInRoot()
        val indicator = compose.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true)
            .getBoundsInRoot()
        // A switch is 52 dp wide and ends 16 dp before the card does.
        assertThat((indicator.left + indicator.right).value / 2).isWithin(1f).of(switch.right.value - 16f - 26f)
    }
}
