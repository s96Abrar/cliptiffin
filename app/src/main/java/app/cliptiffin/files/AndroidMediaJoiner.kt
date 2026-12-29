package app.cliptiffin.files

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Below this much free space a failed write means that the phone is full (TRD section 8.4). */
internal const val NEARLY_FULL_BYTES = 50_000_000L

/** Puts one picture track and one sound track into an MP4 file with Android's own tools (TRD section 8.4). */
class AndroidMediaJoiner(private val freeSpace: FreeSpace, private val dispatchers: AppDispatchers) : MediaJoiner {

    override suspend fun join(video: File?, audio: File?, out: FileDescriptor): Outcome<JoinedMedia> = join(video?.let(::fromFile), audio?.let(::fromFile), out)

    override suspend fun sound(from: FileDescriptor, out: FileDescriptor): Outcome<JoinedMedia> = join(null, { it.setDataSource(from) }, out)

    /** The extractor keeps a handle of its own, so the file can be closed at once. */
    private fun fromFile(file: File): (MediaExtractor) -> Unit = { extractor -> file.inputStream().use { extractor.setDataSource(it.fd) } }

    private suspend fun join(video: ((MediaExtractor) -> Unit)?, audio: ((MediaExtractor) -> Unit)?, out: FileDescriptor): Outcome<JoinedMedia> = withContext(dispatchers.io) {
        val sources = mutableListOf<Source>()
        try {
            video?.let { sources += Source.open(it, "video/") ?: return@withContext failed() }
            // A video without any sound is fine; a sound file without sound isn't.
            val sound = (audio ?: video)?.let { Source.open(it, "audio/") }
            if (sound != null) sources += sound else if (audio != null) return@withContext failed()
            if (sources.isEmpty()) return@withContext failed()

            copy(sources, out, currentCoroutineContext())
            if (sources.any { it.isCutShort }) return@withContext failed()
            Outcome.Ok(
                JoinedMedia(
                    durationMs = sources.maxOf { it.endUs } / 1000,
                    height = sources.first().shorterSide.takeIf { video != null },
                    hasAudio = sound != null,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Extractor and muxer throw many kinds, and their texts can hold a path.
            failed()
        } finally {
            sources.forEach { it.extractor.release() }
        }
    }

    private fun failed() = Outcome.Err(AppError(if (freeSpace.bytes() < NEARLY_FULL_BYTES) ErrorCode.STORAGE_FULL else ErrorCode.MERGE_FAILED))

    private fun copy(sources: List<Source>, out: FileDescriptor, context: CoroutineContext) {
        val muxer = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            sources.first().rotation?.let(muxer::setOrientationHint)
            sources.forEach { it.target = muxer.addTrack(it.format) }
            muxer.start()
            var buffer = ByteBuffer.allocateDirect(FIRST_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            while (true) {
                context.ensureActive()
                // Always the track that is behind, so a player never has to jump far for the other one.
                val next = sources.filter { !it.isAtEnd }.minByOrNull { it.timeUs } ?: break
                val size = next.extractor.sampleSize
                if (size > MAX_SAMPLE_BYTES) throw IOException("Sample too big")
                if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect((size * 3 / 2).toInt())
                buffer.clear()
                val read = next.extractor.readSampleData(buffer, 0)
                val isKey = next.extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(0, read, next.timeUs, if (isKey) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(next.target, buffer, info)
                next.advance()
            }
            muxer.stop()                                                // writes the index; throws when the disk was full
            out.sync()                                                  // before the database calls the file finished
        } finally {
            muxer.release()
        }
    }

    /** One track of one file. */
    private class Source(val extractor: MediaExtractor, val format: MediaFormat) {
        var target = -1
        /** The end of the last sample, as far as its beginning tells. */
        var endUs = 0L
            private set
        val timeUs: Long get() = extractor.sampleTime.coerceAtLeast(0)
        val isAtEnd: Boolean get() = extractor.sampleTrackIndex < 0
        val rotation: Int? get() = number(MediaFormat.KEY_ROTATION)?.takeIf { it != 0 }
        val shorterSide: Int? get() = listOfNotNull(number(MediaFormat.KEY_WIDTH), number(MediaFormat.KEY_HEIGHT)).minOrNull()

        /** More than 1 s and more than 2 % is missing. A file without a length can't tell. */
        val isCutShort: Boolean
            get() {
                val promised = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else return false
                val missing = promised - endUs
                return missing > 1_000_000 && missing * 50 > promised
            }

        fun advance() {
            endUs = maxOf(endUs, timeUs)
            extractor.advance()
        }

        private fun number(key: String): Int? = if (format.containsKey(key)) format.getInteger(key) else null

        companion object {
            /** Null when the file has no track of this kind. */
            fun open(setSource: (MediaExtractor) -> Unit, kind: String): Source? {
                val extractor = MediaExtractor()
                try {
                    setSource(extractor)
                    for (track in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(track)
                        if (format.getString(MediaFormat.KEY_MIME)?.startsWith(kind) != true) continue
                        extractor.selectTrack(track)
                        return Source(extractor, format)
                    }
                } catch (e: Exception) {
                    extractor.release()
                    throw e
                }
                extractor.release()
                return null
            }
        }
    }

    private companion object {
        const val FIRST_BUFFER_BYTES = 1 shl 20
        const val MAX_SAMPLE_BYTES = 64L shl 20
    }
}
