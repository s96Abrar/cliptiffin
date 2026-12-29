package app.cliptiffin.engine

import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import java.io.File

interface VideoEngine {
    suspend fun details(url: String): Outcome<ClipDetails>
    suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<DownloadedMedia>
    suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?>
    suspend fun version(): Outcome<String>                              // what `--version` prints, never a stored value
}
data class ClipDetails(
    val id: String, val title: String?, val author: String?, val description: String?, val durationMs: Long?,
    val thumbnailUrl: String?, val isLive: Boolean, val sizes: Map<VideoQuality, Long>,   // only known sizes
)
data class DownloadRequest(
    val jobId: Long, val url: String, val platform: Platform, val kind: DownloadKind,
    val quality: VideoQuality?, val workDir: File,
)
data class DownloadedMedia(val video: File?, val audio: File?)          // raw files, not joined
data class EngineProgress(val percent: Int?, val stage: JobStage)       // null = not known yet
data class CaptionFile(val file: File, val language: String, val automatic: Boolean)
