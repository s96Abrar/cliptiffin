package app.cliptiffin.engine

import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality

data class FormatInfo(
    val id: String, val ext: String, val vcodec: String?, val acodec: String?,
    val width: Int?, val height: Int?, val bytes: Long?, val channels: Int? = null,
)

/** Foresees which files the commands in [YtDlpCommands] fetch, and adds up their sizes. Pure Kotlin. */
object FormatSizes {

    /** Only sizes that are known completely: the video without its sound would promise too little. */
    fun estimate(platform: Platform, formats: List<FormatInfo>): Map<VideoQuality, Long> = buildMap {
        for (quality in VideoQuality.entries) {
            val chosen = choose(platform, quality, formats)
            val sizes = chosen.mapNotNull { it.bytes?.takeIf { bytes -> bytes > 0 } }
            if (chosen.isNotEmpty() && sizes.size == chosen.size) put(quality, sizes.sum())
        }
    }

    internal fun choose(platform: Platform, quality: VideoQuality, formats: List<FormatInfo>): List<FormatInfo> = when (platform) {
        Platform.YOUTUBE -> youtube(YtDlpCommands.shortSide(quality), formats)
        Platform.FACEBOOK -> listOfNotNull(
            YtDlpCommands.facebookOrder(quality).firstNotNullOfOrNull { id -> formats.find { it.id == id } }
                ?: formats.lastOrNull { it.ext == "mp4" && it.vcodec != NONE && it.acodec != NONE },
        )
    }

    /** `-S res:H`: the largest picture not above H, else the smallest above it. Of two equals the bigger file. */
    private fun youtube(limit: Int, formats: List<FormatInfo>): List<FormatInfo> {
        val pictures = formats.filter { it.ext == "mp4" && it.acodec == NONE && it.vcodec.orEmpty().startsWith("avc1") && it.side() > 0 }
        val side = pictures.map { it.side() }.filter { it <= limit }.maxOrNull() ?: pictures.minOfOrNull { it.side() }
        val sound = formats.filter { it.ext == "m4a" && it.vcodec == NONE && it.acodec.orEmpty().startsWith("mp4a") && (it.channels ?: 2) <= 2 }
        val picture = pictures.filter { it.side() == side }.maxByOrNull { it.bytes ?: 0 } ?: return emptyList()
        return listOfNotNull(picture, sound.maxByOrNull { it.bytes ?: 0 })
    }

    private fun FormatInfo.side(): Int = listOfNotNull(width, height).minOrNull() ?: 0

    private const val NONE = "none"
}
