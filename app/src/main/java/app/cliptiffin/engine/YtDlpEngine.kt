package app.cliptiffin.engine

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.link.LinkParser
import app.cliptiffin.link.ParsedLink
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Details and captions are over in seconds. One that hangs would hold up all others. */
private const val SHORT_CALL_MS = 180_000L
private const val DETAIL_LENGTH = 2_000
private const val DETAIL_SOURCE_LENGTH = 20_000

/** Runs yt-dlp. No exception but a cancellation ever leaves this class, and no raw output of the engine (TRD §8.5). */
class YtDlpEngine(
    private val program: EngineProgram,
    private val updater: EngineUpdater,
    private val gate: EngineGate,
    private val dispatchers: AppDispatchers,
) : VideoEngine {

    override suspend fun details(url: String): Outcome<ClipDetails> = call(url) { link ->
        val answer = gate.details { runShort(YtDlpCommands.details(), url) }
        Outcome.Ok(EngineDetails.read(answer, link.platform))
    }

    override suspend fun download(req: DownloadRequest, onProgress: (EngineProgress) -> Unit): Outcome<DownloadedMedia> =
        call(req.url) { link ->
            if (link.platform != req.platform) return@call refused(ErrorCode.UNKNOWN)
            req.workDir.mkdirs()
            val output = DownloadOutput(twoFiles = req.kind == DownloadKind.VIDEO && req.platform == Platform.YOUTUBE)
            gate.download {
                onProgress(EngineProgress(null, JobStage.FETCHING))
                runInterruptible {
                    program.run(YtDlpCommands.download(req), req.url) { line ->
                        output.read(line)?.let { onProgress(EngineProgress(it, JobStage.DOWNLOADING)) }
                    }
                }
            }
            if (output.skippedLive) return@call refused(ErrorCode.LIVE_NOT_SUPPORTED)
            val files = output.files.map(::File).filter { it.parentFile == req.workDir && it.length() > 0 }
            if (req.kind != DownloadKind.VIDEO) {
                val sound = files.lastOrNull() ?: return@call refused(ErrorCode.FORMAT_UNAVAILABLE)
                return@call Outcome.Ok(DownloadedMedia(video = null, audio = sound))
            }
            val video = files.lastOrNull { it.extension == "mp4" } ?: return@call refused(ErrorCode.FORMAT_UNAVAILABLE)
            val sound = files.lastOrNull { it.extension == "m4a" }
            // Hardly ever: a video without its sound is right only when the site has none.
            if (req.platform == Platform.YOUTUBE && sound == null) {
                val answer = gate.details { runShort(YtDlpCommands.details(), req.url) }
                if (EngineDetails.hasSound(answer)) return@call refused(ErrorCode.FORMAT_UNAVAILABLE)
            }
            Outcome.Ok(DownloadedMedia(video, sound))
        }

    override suspend fun captions(url: String, languages: List<String>, workDir: File): Outcome<CaptionFile?> = call(url) {
        workDir.mkdirs()
        for (pass in CaptionPass.entries) {
            captionFiles(workDir).forEach { it.delete() }
            // YouTube often refuses the second language (429) after giving the first. One good file is enough.
            val failure = try {
                gate.details { runShort(YtDlpCommands.captions(pass, languages, workDir), url) }
                null
            } catch (e: EngineFailure) {
                e
            }
            val file = bestCaption(captionFiles(workDir).filter { it.extension != "part" }, languages) ?: if (failure == null) continue else throw failure
            return@call Outcome.Ok(CaptionFile(file, file.captionLanguage().removeSuffix("-orig"), pass == CaptionPass.AUTOMATIC))
        }
        Outcome.Ok(null)
    }

    override suspend fun version(): Outcome<String> = started {
        Outcome.Ok(gate.details { runShort(YtDlpCommands.version, null) }.trim())
    }

    /** The last check before a link becomes part of a command: LinkParser itself must have made it, and it's no share link. */
    private suspend fun <T> call(url: String, block: suspend (ParsedLink) -> Outcome<T>): Outcome<T> {
        val link = (LinkParser.parse(url) as? Outcome.Ok)?.value
        if (link == null || link.needsResolve || link.canonicalUrl != url) return refused(ErrorCode.UNKNOWN)
        return started { block(link) }
    }

    private suspend fun <T> started(block: suspend () -> Outcome<T>): Outcome<T> = withContext(dispatchers.io) {
        try {
            val ready = updater.ensureReady()
            if (ready is Outcome.Err) ready else block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A stopped program looks like a failed one. Once cancelled, it is never an error.
            currentCoroutineContext().ensureActive()
            Outcome.Err(toError(e))
        }
    }

    /** The timeout uses the clock of the IO dispatcher, so a test's virtual time can't cut a real call short. */
    private suspend fun runShort(options: List<String>, url: String?): String =
        withTimeoutOrNull(SHORT_CALL_MS) { runInterruptible { program.run(options, url) } } ?: throw EngineFailure("timed out")

    private fun toError(e: Exception): AppError = when {
        e !is EngineFailure -> AppError(ErrorCode.UNKNOWN)               // its message may hold a title or a link
        !e.started -> AppError(ErrorCode.ENGINE_NOT_READY)
        else -> AppError(YtDlpErrorMapper.map(e.output), detailOf(e.output))
    }

    /** Cleaned before it is cut, so no half link is left at the beginning. */
    private fun detailOf(output: String) = Redactor.redact(output.takeLast(DETAIL_SOURCE_LENGTH)).takeLast(DETAIL_LENGTH).trim()

    private fun refused(code: ErrorCode) = Outcome.Err(AppError(code))

    private fun captionFiles(folder: File): List<File> =
        folder.listFiles { file -> file.name.startsWith("subs.") }.orEmpty().sortedBy { it.name }

    /** The wanted languages in their order, then the one the video is spoken in, then the first by name. */
    private fun bestCaption(files: List<File>, languages: List<String>): File? =
        languages.firstNotNullOfOrNull { wanted ->
            files.find { it.captionLanguage().substringBefore('-') == wanted.substringBefore('-') }
        } ?: files.find { it.captionLanguage().endsWith("-orig") } ?: files.firstOrNull()

    /** `subs.en-orig.json3` → `en-orig` */
    private fun File.captionLanguage() = name.removePrefix("subs.").substringBeforeLast('.')
}
