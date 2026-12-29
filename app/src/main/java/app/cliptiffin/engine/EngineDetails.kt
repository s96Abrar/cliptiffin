package app.cliptiffin.engine

import app.cliptiffin.core.Platform
import kotlin.math.roundToLong
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the answer of `--dump-single-json`. Pure Kotlin. An answer that is no such JSON throws a SerializationException. */
internal object EngineDetails {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun read(answer: String, platform: Platform): ClipDetails {
        val video = json.decodeFromString<Video>(answer)
        return ClipDetails(
            id = video.id,
            title = video.title,
            author = video.uploader ?: video.channel,
            description = video.description,
            durationMs = video.duration?.takeIf { it > 0 }?.let { (it * 1000).roundToLong() },
            thumbnailUrl = video.thumbnail,
            isLive = video.isLive == true || video.liveStatus == "is_live" || video.liveStatus == "is_upcoming",
            sizes = FormatSizes.estimate(platform, video.formats.map { it.toInfo() }),
        )
    }

    fun formats(answer: String): List<FormatInfo> = json.decodeFromString<Video>(answer).formats.map { it.toInfo() }

    /** True when the site has sound for this video in any form. */
    fun hasSound(answer: String): Boolean = formats(answer).any { it.acodec != null && it.acodec != "none" }

    private fun Format.toInfo() = FormatInfo(id, ext, vcodec, acodec, width?.toInt(), height?.toInt(), (size ?: sizeAbout)?.toLong(), channels?.toInt())

    // Numbers are read as Double: yt-dlp writes some of them with a decimal point now and then.
    @Serializable
    private class Video(
        val id: String,
        val title: String? = null,
        val uploader: String? = null,
        val channel: String? = null,
        val description: String? = null,
        val duration: Double? = null,
        val thumbnail: String? = null,
        @SerialName("is_live") val isLive: Boolean? = null,
        @SerialName("live_status") val liveStatus: String? = null,
        val formats: List<Format> = emptyList(),
    )

    @Serializable
    private class Format(
        @SerialName("format_id") val id: String,
        val ext: String = "",
        val vcodec: String? = null,
        val acodec: String? = null,
        val width: Double? = null,
        val height: Double? = null,
        @SerialName("audio_channels") val channels: Double? = null,
        @SerialName("filesize") val size: Double? = null,
        @SerialName("filesize_approx") val sizeAbout: Double? = null,
    )
}
