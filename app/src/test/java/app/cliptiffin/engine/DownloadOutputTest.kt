package app.cliptiffin.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The lines are what yt-dlp 2026.12.12 printed in Android's own Python, with other numbers. */
class DownloadOutputTest {

    private fun DownloadOutput.readAll(text: String) = text.trimIndent().lines().mapNotNull(::read)

    @Test
    fun `a picture and its sound count to 100 once`() {
        val output = DownloadOutput(twoFiles = true)
        val shown = output.readAll(
            """
            [info] AAAAAAAAAAA: Downloading 2 format(s): 136, 140
            [download] Destination: /c/work/7/media.136.mp4
            [download]   0.0% of    2.86MiB at  Unknown B/s ETA Unknown
            [download]  50.5% of    2.86MiB at   26.27MiB/s ETA 00:00
            [download]  50.9% of    2.86MiB at   26.27MiB/s ETA 01:02:03
            [download] 100.0% of    2.86MiB at  485.14MiB/s ETA 00:00
            [download] 100% of    2.86MiB in 00:00:00 at 318.78MiB/s
            [download] Destination: /c/work/7/media.140.m4a
            [download]   0.0% of    1.00MiB at  Unknown B/s ETA Unknown
            [download]  34.9% of ~  1.00MiB at  271.30MiB/s ETA 00:00
            [download] 100% of    1.00MiB in 00:00:00 at 318.78MiB/s
            """,
        )
        assertThat(shown).containsExactly(0, 45, 90, 93, 100).inOrder()
        assertThat(output.files).containsExactly("/c/work/7/media.136.mp4", "/c/work/7/media.140.m4a").inOrder()
    }

    @Test
    fun `one file, resumed, never goes backwards`() {
        val output = DownloadOutput(twoFiles = false)
        val shown = output.readAll(
            """
            [download] Resuming download at byte 1019979
            [download] Destination: /c/work/7/audio.140.m4a
            [download]  33.9% of    2.86MiB at    1.27MiB/s ETA 00:03
            [download]  12.0% of    2.86MiB at    1.27MiB/s ETA 00:03
            [download]  60.0% of    2.86MiB at    1.27MiB/s ETA 00:03
            """,
        )
        assertThat(shown).containsExactly(33, 60).inOrder()
        assertThat(output.files).containsExactly("/c/work/7/audio.140.m4a")
    }

    @Test
    fun `a file that was complete before is found too`() {
        val output = DownloadOutput(twoFiles = true)
        output.readAll(
            """
            [download] /c/work/7/media.136.mp4 has already been downloaded
            [download] 100% of    2.86MiB
            [download] /c/work/7/media.140.m4a has already been downloaded
            [download] 100% of    2.86MiB
            """,
        )
        assertThat(output.files).hasSize(2)
        assertThat(output.skippedLive).isFalse()
    }

    @Test
    fun `a live video is noticed`() {
        val output = DownloadOutput(twoFiles = true)
        assertThat(output.read("[download] Any title 100% of it 2026-12-28 21:49 does not pass filter (!is_live), skipping ..")).isNull()
        assertThat(output.skippedLive).isTrue()
        assertThat(output.files).isEmpty()
    }
}
