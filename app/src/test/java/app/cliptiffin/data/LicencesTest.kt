package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.AppDispatchers
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LicencesTest {
    private val licences = Licences(
        ApplicationProvider.getApplicationContext<Context>().assets,
        AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined),
    )

    @Test
    fun `TC-SET-6 every part has a licence text and an address`() = runTest {
        val parts = licences.parts()
        assertThat(parts.map { it.name }).containsNoDuplicates()
        // The app itself, what makes it GPL-3.0, and libraries nobody sees because they are inside the Python bundle.
        assertThat(parts.map { it.name }).containsAtLeast("ClipTiffin", "youtubedl-android", "yt-dlp", "Python", "mutagen", "GNU Readline", "OpenSSL", "QuickJS", "Schibsted Grotesk")
        for (part in parts) {
            assertWithMessage(part.name).that(part.licence).isNotEmpty()
            assertWithMessage(part.name).that(part.url).startsWith("https://")
            assertWithMessage(part.name).that(licences.lines(part).sumOf { it.length }).isAtLeast(400)
        }
    }

    @Test
    fun `TC-SET-6 two texts are shown one after the other`() = runTest {
        val jackson = licences.parts().single { it.name == "Jackson" }
        val lines = licences.lines(jackson)
        assertThat(lines.first { it.isNotBlank() }).contains("Apache License")
        assertThat(lines).contains("# Jackson JSON processor")
        assertThat(lines.none { it.contains('\r') }).isTrue()
    }
}
