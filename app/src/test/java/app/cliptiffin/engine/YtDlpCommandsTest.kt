package app.cliptiffin.engine

import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

class YtDlpCommandsTest {

    private val work = File("/data/user/0/app.cliptiffin/cache/work/7")
    private val common = listOf(
        "--ignore-config", "--no-playlist", "--newline", "--no-mtime", "--socket-timeout", "20", "-R", "3",
        "--use-extractors", "youtube,facebook,facebook:reel",
    )

    private fun request(platform: Platform, kind: DownloadKind, quality: VideoQuality? = null, workDir: File = work) =
        DownloadRequest(7, "https://www.youtube.com/watch?v=AAAAAAAAAAA", platform, kind, quality, workDir)

    private fun ending(name: String) = listOf("--match-filters", "!is_live", "--continue", "-o", "${work.path}/$name.%(format_id)s.%(ext)s")

    @Test
    fun `TC-CMD-1 details`() {
        assertThat(YtDlpCommands.details()).isEqualTo(common + listOf("--dump-single-json", "--skip-download"))
        assertThat(YtDlpCommands.version).containsExactly("--version")
    }

    @Test
    fun `TC-CMD-1 video from YouTube, every quality`() {
        val sides = mapOf(
            null to 1080, VideoQuality.BEST to 1080, VideoQuality.P720 to 720, VideoQuality.P480 to 480, VideoQuality.DATA_SAVER to 360,
        )
        for ((quality, side) in sides) {
            assertThat(YtDlpCommands.download(request(Platform.YOUTUBE, DownloadKind.VIDEO, quality))).isEqualTo(
                common + listOf("-f", "bv[vcodec^=avc1][ext=mp4],ba[ext=m4a][acodec^=mp4a][audio_channels<=?2]", "-S", "res:$side") + ending("media"),
            )
        }
        assertThat(sides.keys).containsAtLeastElementsIn(VideoQuality.entries)
    }

    @Test
    fun `TC-CMD-1 video from Facebook, every quality`() {
        val orders = mapOf(
            null to "hd/sd/b[ext=mp4]", VideoQuality.BEST to "hd/sd/b[ext=mp4]", VideoQuality.P720 to "hd/sd/b[ext=mp4]",
            VideoQuality.P480 to "sd/hd/b[ext=mp4]", VideoQuality.DATA_SAVER to "sd/hd/b[ext=mp4]",
        )
        for ((quality, order) in orders) {
            assertThat(YtDlpCommands.download(request(Platform.FACEBOOK, DownloadKind.VIDEO, quality)))
                .isEqualTo(common + listOf("-f", order) + ending("media"))
        }
    }

    @Test
    fun `TC-CMD-1 sound and speech from both sites`() {
        for (platform in Platform.entries) {
            for ((kind, name) in listOf(DownloadKind.AUDIO to "audio", DownloadKind.SPEECH to "speech")) {
                assertThat(YtDlpCommands.download(request(platform, kind)))
                    .isEqualTo(common + listOf("-f", "ba[ext=m4a][acodec^=mp4a][audio_channels<=?2]/sd/hd/b[ext=mp4]") + ending(name))
            }
        }
    }

    @Test
    fun `TC-CMD-1 captions, every pass`() {
        val end = listOf("-o", "${work.path}/subs")
        val formats = listOf("--sub-format", "json3/vtt/srt/best")
        assertThat(YtDlpCommands.captions(CaptionPass.HUMAN, listOf("bn", "en"), work))
            .isEqualTo(common + listOf("--skip-download", "--write-subs", "--sub-langs", "bn.*,en.*") + formats + end)
        assertThat(YtDlpCommands.captions(CaptionPass.AUTOMATIC, listOf("bn", "en"), work)).isEqualTo(
            common + listOf("--skip-download", "--write-auto-subs", "--sub-langs", ".*-orig,bn.*,en.*") + formats +
                listOf("--extractor-args", "youtube:skip=translated_subs") + end,
        )
        assertThat(YtDlpCommands.captions(CaptionPass.HUMAN_ANY, listOf("bn", "en"), work))
            .isEqualTo(common + listOf("--skip-download", "--write-subs", "--sub-langs", "all,-live_chat") + formats + end)
    }

    @Test
    fun `TC-SEC-2 only checked language codes get in`() {
        val hostile = listOf("--exec", "en --exec rm", "en,all", "e", "EN", "en\n--exec", ".*", "en-US;x", "\"", "")
        assertThat(YtDlpCommands.captions(CaptionPass.HUMAN, hostile + "pt-BR", work)[common.size + 3]).isEqualTo("pt-BR.*")
        assertThat(YtDlpCommands.captions(CaptionPass.HUMAN, hostile, work)[common.size + 3]).isEqualTo("en.*")
    }

    @Test
    fun `TC-SEC-2 a link in the request never reaches the options`() {
        val hostile = "https://www.youtube.com/watch?v=AAAAAAAAAAA\n--exec \"rm -rf /\""
        for (kind in DownloadKind.entries) {
            val options = YtDlpCommands.download(request(Platform.YOUTUBE, kind).copy(url = hostile))
            assertThat(options.none { "exec" in it || "\n" in it || "http" in it }).isTrue()
        }
    }

    @Test
    fun `a percent sign in the folder's name stays a percent sign`() {
        val options = YtDlpCommands.download(request(Platform.YOUTUBE, DownloadKind.VIDEO, workDir = File("/a/%(id)s/7")))
        assertThat(options.last()).isEqualTo("/a/%%(id)s/7/media.%(format_id)s.%(ext)s")
    }
}
