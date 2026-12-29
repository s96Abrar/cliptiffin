package app.cliptiffin.transcript

import androidx.room.withTransaction
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.engine.CaptionFile
import app.cliptiffin.engine.DownloadRequest
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.files.FreeSpace
import app.cliptiffin.files.JoinedMedia
import app.cliptiffin.files.MediaJoiner
import app.cliptiffin.jobs.fits
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface TranscriptOutcome {
    /** The text is there and the job is DONE, in one step. */
    data object Stored : TranscriptOutcome
    /** No captions; the sound waits for Wi-Fi. */
    data object NeedsMediaNetwork : TranscriptOutcome
    data class Failed(val error: AppError) : TranscriptOutcome
}

/**
 * Finds the words of one clip (TRD section 9.1): the site's captions, else the sound to the service the owner agreed to.
 * A text that is there already is never replaced. Only JobRunner calls it.
 */
class TranscriptJob(
    private val db: ClipTiffinDatabase,
    private val engine: VideoEngine,
    private val service: TranscriptService,
    private val joiner: MediaJoiner,
    private val media: MediaRepository,
    private val transcripts: TranscriptRepository,
    private val settings: SettingsRepository,
    private val keys: ServiceKeyStore,
    private val network: NetworkMonitor,
    private val freeSpace: FreeSpace,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    /** The languages of the phone, the first one first, as codes. */
    private val phoneLanguages: () -> List<String>,
) {
    suspend fun run(job: JobEntity, clip: ClipEntity, workDir: File, onProgress: (EngineProgress) -> Unit): TranscriptOutcome = withContext(dispatchers.io) {
        if (db.transcripts().idOfClip(clip.id) != null) return@withContext store(job, null, TranscriptSource.CAPTIONS, emptyList())
        // The sound went out and the job was cut off before the answer: the service may have counted it, so the owner decides.
        if (File(workDir, TranscriptService.SENT).exists()) return@withContext failed(ErrorCode.TRANSCRIBE_FAILED)
        if (!job.needsMedia) {
            onProgress(EngineProgress(null, JobStage.FETCHING))
            val found = when (val answer = engine.captions(clip.canonicalUrl, languages(), workDir)) {
                is Outcome.Err -> return@withContext TranscriptOutcome.Failed(answer.error)
                is Outcome.Ok -> answer.value
            }
            val lines = found?.let(::read).orEmpty()
            if (found != null && lines.isNotEmpty()) {
                return@withContext store(job, found.language, if (found.automatic) TranscriptSource.AUTO_CAPTIONS else TranscriptSource.CAPTIONS, lines)
            }
        }
        if ((clip.durationMs ?: 0) > LONGEST_MS) return@withContext failed(ErrorCode.TOO_LONG)
        if (!mayAsk()) return@withContext failed(ErrorCode.SERVICE_KEY_NEEDED)
        // From here on it is as big as a download, so it follows the same rule about Wi-Fi.
        if (db.jobs().setNeedsMedia(job.id) == 0) return@withContext failed(ErrorCode.CANCELLED)
        if (!job.copy(needsMedia = true).fits(network.state.value, settings.settings.first().wifiOnly)) return@withContext TranscriptOutcome.NeedsMediaNetwork
        onProgress(EngineProgress(null, JobStage.TRANSCRIBING))
        listen(job, clip, workDir)
    }

    private suspend fun listen(job: JobEntity, clip: ClipEntity, workDir: File): TranscriptOutcome {
        val missing = NEEDED_BYTES - freeSpace.bytes()
        if (missing > 0) return TranscriptOutcome.Failed(AppError(ErrorCode.STORAGE_FULL, bytesNeeded = missing))
        val speech = File(workDir, "$SPEECH.m4a")
        // A half fetched file may stay for the next try, as with every download. The sound that is sent may not.
        var fetching = false
        try {
            speech.delete()
            val sound = fromStored(clip, speech) ?: run {
                fetching = true
                val request = DownloadRequest(job.id, clip.canonicalUrl, clip.platform, DownloadKind.SPEECH, null, workDir)
                val file = when (val answer = engine.download(request) { }) {
                    is Outcome.Err -> return TranscriptOutcome.Failed(answer.error)
                    is Outcome.Ok -> answer.value.audio ?: return failed(ErrorCode.TRANSCRIBE_FAILED)
                }
                fetching = false
                into(speech) { joiner.join(null, file, it.fd) }.also { file.delete() }
            }
            val length = when (sound) {
                // The words for this code are about saving a video.
                is Outcome.Err -> return if (sound.error.code == ErrorCode.MERGE_FAILED) failed(ErrorCode.TRANSCRIBE_FAILED) else TranscriptOutcome.Failed(sound.error)
                is Outcome.Ok -> sound.value.durationMs
            }
            // The site doesn't always say how long a clip is. A second more is only the way sound is packed.
            if (length > LONGEST_MS + 1_000 || speech.length() > GroqTranscriptService.MOST_BYTES) return failed(ErrorCode.TOO_LONG)
            // The owner may have turned it off while the sound came in.
            if (!mayAsk()) return failed(ErrorCode.SERVICE_KEY_NEEDED)
            return when (val answer = service.transcribe(speech, settings.settings.first().transcriptLanguage)) {
                is Outcome.Err -> TranscriptOutcome.Failed(answer.error)
                is Outcome.Ok -> store(job, answer.value.language, TranscriptSource.SERVICE, answer.value.segments)
            }
        } finally {
            // Plain file calls: they also run when the job was cancelled.
            speech.delete()
            if (!fetching) workDir.listFiles { file -> file.name.startsWith("$SPEECH.") }.orEmpty().forEach { it.delete() }
        }
    }

    /** From the audio on the phone, else from the video. Null when there is none, or none that can be read. */
    private suspend fun fromStored(clip: ClipEntity, speech: File): Outcome.Ok<JoinedMedia>? {
        for (kind in listOf(MediaKind.AUDIO, MediaKind.VIDEO)) {
            val file = db.media().ofKind(clip.id, kind)?.takeIf { it.deletedAt == null } ?: continue
            val answer = media.read(file) { from -> into(speech) { joiner.sound(from, it.fd) } }
            if (answer is Outcome.Ok) return answer
        }
        return null
    }

    private suspend fun <T> into(file: File, write: suspend (RandomAccessFile) -> T): T = RandomAccessFile(file, "rw").use {
        it.setLength(0)
        write(it)
    }

    private suspend fun mayAsk(): Boolean = settings.settings.first().consentedService == ServiceId.GROQ && keys.read() != null

    /** The language of Settings. On "Same as the video" those of the phone, then English. */
    private suspend fun languages(): List<String> =
        settings.settings.first().transcriptLanguage?.let(::listOf) ?: (phoneLanguages().filter { it.isNotEmpty() }.take(MOST_LANGUAGES) + "en").distinct()

    private fun read(captions: CaptionFile): List<Segment> {
        val file = captions.file
        val lines = if (file.length() in 1..MOST_CAPTION_BYTES) CaptionParser.parse(file.readText(), file.extension, captions.automatic) else emptyList()
        file.delete()
        return lines
    }

    /** The row decides: a job that was cancelled in the last moment stores nothing. The clip may have moved into another one. */
    private suspend fun store(job: JobEntity, language: String?, source: TranscriptSource, lines: List<Segment>): TranscriptOutcome = withContext(NonCancellable) {
        db.withTransaction {
            if (db.jobs().finish(job.id, clock.now()) == 0) return@withTransaction failed(ErrorCode.CANCELLED)
            val clipId = db.jobs().byId(job.id)?.clipId ?: return@withTransaction failed(ErrorCode.CANCELLED)
            // The owner may have added a text by hand meanwhile. That one stays.
            if (db.transcripts().idOfClip(clipId) == null && lines.isNotEmpty()) transcripts.replace(clipId, language, source, lines)
            TranscriptOutcome.Stored
        }
    }

    private fun failed(code: ErrorCode) = TranscriptOutcome.Failed(AppError(code))

    companion object {
        /** FR-12: clips of up to 20 minutes. */
        const val LONGEST_MS = 20 * 60_000L
        /** The sound comes in once and is copied once, 24 MB each at most. The rest is room for the phone itself. */
        const val NEEDED_BYTES = 100_000_000L
        private const val MOST_CAPTION_BYTES = 16_000_000L
        private const val MOST_LANGUAGES = 3
        private const val SPEECH = "speech"
    }
}
