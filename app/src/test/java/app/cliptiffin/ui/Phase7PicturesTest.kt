package app.cliptiffin.ui

import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.createBitmap
import app.cliptiffin.Look
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.matchesLooks
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareTarget
import app.cliptiffin.ui.clip.ClipActions
import app.cliptiffin.ui.clip.ClipScreen
import app.cliptiffin.ui.clip.ClipUiState
import app.cliptiffin.ui.shareout.ShareActions
import app.cliptiffin.ui.shareout.ShareBody
import app.cliptiffin.ui.shareout.stateOf
import app.cliptiffin.ui.theme.ClipTiffinTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The screens of phase 7. */
@RunWith(RobolectricTestRunner::class)
class Phase7PicturesTest {

    private companion object {
        const val NOW = 1_767_708_000_000L
    }

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val row = Samples.ridge

    // --- S-11 ---

    private fun file(kind: MediaKind, bytes: Long) =
        MediaFileEntity(clipId = row.id, kind = kind, uri = "", inGallery = true, mime = "", sizeBytes = bytes, lastUsedAt = 0, createdAt = 0)

    private fun share(name: String, kind: ShareKind, video: Long? = null, looks: List<Look> = Look.everywhere) {
        val clip = ClipView(row, "https://example.com/", "https://example.com/", null, emptyMap(), video?.let { file(MediaKind.VIDEO, it) }, null, false)
        val apps = listOf(ShareTarget("a", "WhatsApp"), ShareTarget("b", "WhatsApp Business"), ShareTarget("c", "Facebook"))
        compose.matchesLooks(name, looks, sheet = true) {
            // Not the real apps' pictures: they aren't ours to put into the repository.
            ShareBody(stateOf(clip, kind, apps), ShareActions(), icon = { app, size -> createBitmap(size, size).apply { eraseColor(if (app.packageName == "c") Color.BLUE else Color.GRAY) } })
        }
    }

    @Test
    fun `TC-UI-1 share the link`() = share("share-link", ShareKind.LINK, video = 188_000_000)

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun `TC-UI-1 share the link on a small landscape screen reaches More`() {
        val clip = ClipView(row, "https://example.com/", "https://example.com/", null, emptyMap(), null, null, false)
        val apps = listOf(ShareTarget("a", "WhatsApp"), ShareTarget("b", "WhatsApp Business"), ShareTarget("c", "Facebook"))
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                ShareBody(stateOf(clip, ShareKind.LINK, apps), ShareActions(), icon = { _, size -> createBitmap(size, size) })
            }
        }
        compose.onNode(hasText("More") and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `TC-UI-1 share a large video`() = share("share-video", ShareKind.VIDEO, video = 188_000_000, looks = listOf(Look.LIGHT, Look.DARK, Look.LARGE_TEXT))

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 share the link on its side`() = share("share-link-landscape", ShareKind.LINK, video = 188_000_000, looks = listOf(Look.LARGE_TEXT))

    @Test
    fun `TC-UI-1 share a video that isn't here`() = share("share-missing", ShareKind.VIDEO, looks = listOf(Look.LIGHT, Look.LARGE_TEXT))

    // --- The clip page with a stored video (phase 7, step C) ---

    private fun clip(name: String, state: ClipUiState.Ready, looks: List<Look> = Look.everywhere) = compose.matchesLooks(name, looks) {
        Box(Modifier.fillMaxSize()) {
            ClipScreen(state, null, NOW, ClipActions(), percent = { null }, hasDetails = { false })
        }
    }

    private fun stored(row: ClipRow, video: Long? = null, audio: Long? = null) = ClipUiState.Ready(
        ClipView(row, "https://example.com/", "https://example.com/", null, emptyMap(), video?.let { file(MediaKind.VIDEO, it) }, audio?.let { file(MediaKind.AUDIO, it) }, false),
        askFinished = false, showSlotHint = false, offline = false, slow = false, finishSetup = false,
        jobs = emptyMap(), waiting = emptyMap(), quality = VideoQuality.P720, autoUpdate = true,
    )

    @Test
    fun `TC-UI-1 clip page with a stored video`() = clip("clip-stored-video", stored(Samples.redis, video = 188_000_000))

    @Test
    fun `TC-UI-1 clip page with the audio only`() =
        clip("clip-stored-audio", stored(Samples.ridge.copy(slots = Samples.slots(audio = SlotStatus.STORED)), audio = 17_000_000))
}
