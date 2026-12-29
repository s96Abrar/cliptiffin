package app.cliptiffin.ui.shareout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.share.LARGE_VIDEO_BYTES
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareTarget
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+h900dp")
class ShareSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<Any?>()
    private val whatsApp = ShareTarget("com.whatsapp", "WhatsApp")
    private val hint = hasText("WhatsApp may refuse", substring = true)

    private fun show(kind: ShareKind, video: Long?) {
        val file = video?.let { MediaFileEntity(clipId = 1, kind = MediaKind.VIDEO, uri = "", inGallery = true, mime = "", sizeBytes = it, lastUsedAt = 0, createdAt = 0) }
        val clip = ClipView(Samples.ridge, "https://example.com/", "https://example.com/", null, emptyMap(), file, null, false)
        val actions = ShareActions(onKind = { did += it }, onSend = { did += it }, onCopy = { did += "copy" }, onGet = { did += "get" })
        compose.setContent { ClipTiffinTheme { ShareBody(stateOf(clip, kind, listOf(whatsApp)), actions) { _, _ -> null } } }
    }

    @Test
    fun `TC-SHR-4 link chosen, sizes shown, all ways offered`() {
        show(ShareKind.LINK, video = 188_000_000)
        compose.onNode(hasText("Link") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Video") and hasText("188 MB")).assertIsNotSelected().performClick()
        compose.onNode(hasText("Audio") and hasText("Not on this phone")).assertIsDisplayed()
        compose.onNode(hasText("Sends the title and the YouTube link.")).assertIsDisplayed()
        compose.onNode(hint).assertDoesNotExist()
        for (way in listOf("WhatsApp", "Copy", "More")) compose.onNode(hasText(way)).performClick()
        assertThat(did).containsExactly(ShareKind.VIDEO, whatsApp, "copy", null).inOrder()
    }

    @Test
    fun `TC-SHR-4 no hint at the limit, and no Copy for a file`() {
        show(ShareKind.VIDEO, video = LARGE_VIDEO_BYTES)
        compose.onNode(hint).assertDoesNotExist()
        compose.onNode(hasText("Copy")).assertDoesNotExist()
        compose.onNode(hasText("More")).assertIsDisplayed()
    }

    @Test
    fun `TC-SHR-4 the hint one byte over`() {
        show(ShareKind.VIDEO, video = LARGE_VIDEO_BYTES + 1)
        compose.onNode(hint).assertIsDisplayed()
    }

    @Test
    fun `TC-SHR-5 not here - one button instead of the apps`() {
        show(ShareKind.VIDEO, video = null)
        compose.onNode(hasText("WhatsApp")).assertDoesNotExist()
        compose.onNode(hasText("More")).assertDoesNotExist()
        compose.onNode(hasText("Get video, then share")).performClick()
        assertThat(did).containsExactly("get")
    }

    @Test
    @Config(qualifiers = "w360dp-h900dp")
    fun `five ways are one row of equal columns on a normal phone`() {
        val apps = listOf(whatsApp, ShareTarget("com.whatsapp.w4b", "WhatsApp Business"), ShareTarget("com.facebook.katana", "Facebook"))
        val clip = ClipView(Samples.ridge, "https://example.com/", "https://example.com/", null, emptyMap(), null, null, false)
        compose.setContent { ClipTiffinTheme { ShareBody(stateOf(clip, ShareKind.LINK, apps), ShareActions()) { _, _ -> null } } }
        val places = listOf("WhatsApp", "WhatsApp Business", "Facebook", "Copy", "More").map { compose.onNode(hasText(it) and hasClickAction()).fetchSemanticsNode().boundsInRoot }
        assertThat(places.map { it.top }.toSet()).hasSize(1)
        assertThat(places.map { it.width.toInt() }.let { it.max() - it.min() }).isAtMost(1)
    }
}
