package app.cliptiffin.files

import app.cliptiffin.core.Outcome
import java.io.File
import java.io.FileDescriptor

/** [height] is the shorter side. */
data class JoinedMedia(val durationMs: Long, val height: Int?, val hasAudio: Boolean)

interface MediaJoiner {
    /** Copies samples without re-encoding. [out] is open for reading and writing. Without [video] it writes sound only. */
    suspend fun join(video: File?, audio: File?, out: FileDescriptor): Outcome<JoinedMedia>

    /** Only the sound of a stored video or audio, for a transcript. A video without sound is MERGE_FAILED. */
    suspend fun sound(from: FileDescriptor, out: FileDescriptor): Outcome<JoinedMedia>
}
