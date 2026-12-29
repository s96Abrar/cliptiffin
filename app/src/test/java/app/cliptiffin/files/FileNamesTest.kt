package app.cliptiffin.files

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileNamesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `TC-FILE-2 names`() {
        val cases = listOf(
            "\uD83D\uDE00".repeat(80) to "\uD83D\uDE00".repeat(40) + " [abc].mp4",
            "\u0995".repeat(300) to "\u0995".repeat(53) + " [abc].mp4",
            "a/b" to "a b [abc].mp4",
            "" to "Clip [abc].mp4",
            "/" to "Clip [abc].mp4",
            ".." to "Clip [abc].mp4",
        )
        for ((title, expected) in cases) {
            val name = FileNames.forMedia(title, "abc", "mp4")
            assertWithMessage(title.take(12)).that(name).isEqualTo(expected)
            assertThat(File(folder.newFolder(), name).createNewFile()).isTrue()
        }
        assertThat(FileNames.forMedia(null, "abc", "mp4")).isEqualTo("Clip [abc].mp4")
        assertThat(("\u0995".repeat(300).let { FileNames.forMedia(it, "abc", "mp4") }).removeSuffix(" [abc].mp4").toByteArray().size)
            .isEqualTo(159)
    }

    @Test
    fun `TC-FILE-2 the cut drops the end only`() {
        val title = "a".repeat(158) + "\u0995" + "b"
        assertThat(FileNames.forMedia(title, "abc", "mp4")).isEqualTo("a".repeat(158) + " [abc].mp4")
    }

    @Test
    fun `TC-FILE-2 site id is cleaned`() {
        assertThat(FileNames.forMedia("x", "a b/c", "mp4")).isEqualTo("x [abc].mp4")
    }
}
