package app.cliptiffin.engine

import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import java.io.File

/**
 * The options for every engine call (TRD §8.2). Pure Kotlin. Only constants, numbers, checked language codes and the
 * app's own folder get in; never a link, a title or shared text.
 */
object YtDlpCommands {

    private val common = listOf(
        "--ignore-config", "--no-playlist", "--newline", "--no-mtime", "--socket-timeout", "20", "-R", "3",
        "--use-extractors", "youtube,facebook,facebook:reel",
    )

    /** AAC in stereo. Without the last two conditions yt-dlp takes surround sound: three times as big, or not playable. */
    private const val SOUND = "ba[ext=m4a][acodec^=mp4a][audio_channels<=?2]"
    private val language = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})?")

    val version = listOf("--version")

    fun details(): List<String> = common + listOf("--dump-single-json", "--skip-download")

    fun download(req: DownloadRequest): List<String> {
        val name = when (req.kind) {
            DownloadKind.VIDEO -> "media"
            DownloadKind.AUDIO -> "audio"
            DownloadKind.SPEECH -> "speech"
        }
        return common + formats(req) +
            listOf("--match-filters", "!is_live", "--continue", "-o", inFolder(req.workDir, "$name.%(format_id)s.%(ext)s"))
    }

    fun captions(pass: CaptionPass, languages: List<String>, workDir: File): List<String> {
        val wanted = languages.filter(language::matches).ifEmpty { listOf("en") }.joinToString(",") { "$it.*" }
        val which = when (pass) {
            CaptionPass.HUMAN -> listOf("--write-subs", "--sub-langs", wanted)
            CaptionPass.AUTOMATIC -> listOf("--write-auto-subs", "--sub-langs", ".*-orig,$wanted")
            CaptionPass.HUMAN_ANY -> listOf("--write-subs", "--sub-langs", "all,-live_chat")
        }
        val source = if (pass == CaptionPass.AUTOMATIC) listOf("--extractor-args", "youtube:skip=translated_subs") else emptyList()
        return common + "--skip-download" + which + listOf("--sub-format", "json3/vtt/srt/best") + source +
            listOf("-o", inFolder(workDir, "subs"))
    }

    /** The shorter side of the picture, which is what people call 720p. Also used by [FormatSizes]. */
    internal fun shortSide(quality: VideoQuality?): Int = when (quality) {
        null, VideoQuality.BEST -> 1080
        VideoQuality.P720 -> 720
        VideoQuality.P480 -> 480
        VideoQuality.DATA_SAVER -> 360
    }

    /** Facebook has two files of its own making. The bigger one comes first for "Better". */
    internal fun facebookOrder(quality: VideoQuality?): List<String> = when (quality) {
        null, VideoQuality.BEST, VideoQuality.P720 -> listOf("hd", "sd")
        VideoQuality.P480, VideoQuality.DATA_SAVER -> listOf("sd", "hd")
    }

    private fun formats(req: DownloadRequest): List<String> = when {
        req.kind != DownloadKind.VIDEO -> listOf("-f", "$SOUND/sd/hd/b[ext=mp4]")
        req.platform == Platform.YOUTUBE ->
            listOf("-f", "bv[vcodec^=avc1][ext=mp4],$SOUND", "-S", "res:${shortSide(req.quality)}")
        else -> listOf("-f", (facebookOrder(req.quality) + "b[ext=mp4]").joinToString("/"))
    }

    /** `%` starts a field name in yt-dlp, so one in the folder's own name is doubled. */
    private fun inFolder(folder: File, name: String) = folder.path.replace("%", "%%") + "/" + name
}

enum class CaptionPass { HUMAN, AUTOMATIC, HUMAN_ANY }                 // tried in this order, see §8.2
