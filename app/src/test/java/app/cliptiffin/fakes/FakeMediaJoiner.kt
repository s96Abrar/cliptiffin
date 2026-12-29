package app.cliptiffin.fakes

import app.cliptiffin.core.Outcome
import app.cliptiffin.files.JoinedMedia
import app.cliptiffin.files.MediaJoiner
import java.io.File
import java.io.FileDescriptor
import java.util.concurrent.CopyOnWriteArrayList

/** Writes nothing. Every call is in [calls] as video and audio. [onJoin] gives the answer; it may suspend. */
class FakeMediaJoiner : MediaJoiner {
    val calls = CopyOnWriteArrayList<Pair<File?, File?>>()
    var onJoin: suspend () -> Outcome<JoinedMedia> = { Outcome.Ok(JoinedMedia(durationMs = 60_000, height = 720, hasAudio = true)) }

    override suspend fun join(video: File?, audio: File?, out: FileDescriptor): Outcome<JoinedMedia> {
        calls += video to audio
        return onJoin()
    }

    /** How often the sound of a stored file was taken. */
    var sounds = 0

    override suspend fun sound(from: FileDescriptor, out: FileDescriptor): Outcome<JoinedMedia> {
        sounds++
        return onJoin()
    }
}
