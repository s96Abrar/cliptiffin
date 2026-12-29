package app.cliptiffin.fakes

import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.engine.CaptionFile
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.DownloadedMedia
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.VideoEngine
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Every address it is given is in [urls]. Set the answers; they may suspend. */
class FakeVideoEngine : VideoEngine {
    val urls = CopyOnWriteArrayList<String>()
    val downloads = CopyOnWriteArrayList<DownloadRequest>()

    var onDetails: suspend (String) -> Outcome<ClipDetails> = { failed(ErrorCode.UNKNOWN) }
    var onDownload: suspend (DownloadRequest, (EngineProgress) -> Unit) -> Outcome<DownloadedMedia> = { _, _ -> failed(ErrorCode.UNKNOWN) }
    var onCaptions: suspend (String, List<String>, File) -> Outcome<CaptionFile?> = { _, _, _ -> Outcome.Ok(null) }
    var onVersion: suspend () -> Outcome<String> = { Outcome.Ok("2026.12.12") }

    override suspend fun details(url: String): Outcome<ClipDetails> {
        urls += url
        return onDetails(url)
    }

    override suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<DownloadedMedia> {
        urls += req.url
        downloads += req
        return onDownload(req, onProgress)
    }

    override suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?> {
        urls += url
        return onCaptions(url, languages, workDir)
    }

    override suspend fun version(): Outcome<String> = onVersion()

    companion object {
        fun failed(code: ErrorCode) = Outcome.Err(AppError(code))
    }
}
