package app.cliptiffin.fakes

import app.cliptiffin.core.Outcome
import app.cliptiffin.transcript.Segment
import app.cliptiffin.transcript.ServiceTranscript
import app.cliptiffin.transcript.TranscriptService
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Asks nobody. Set the answers; they may suspend. [checked] counts the key checks and keeps no key. */
class FakeTranscriptService : TranscriptService {
    @Volatile var checked = 0
    /** The file's name, whether it was there, and the language, for every request. */
    val sent = CopyOnWriteArrayList<Triple<String, Boolean, String?>>()

    var onCheck: suspend () -> Outcome<Unit> = { Outcome.Ok(Unit) }
    var onTranscribe: suspend (File) -> Outcome<ServiceTranscript> = { Outcome.Ok(ServiceTranscript("en", listOf(Segment(0, 2_000, "Heard by the service")))) }

    override suspend fun checkKey(key: String): Outcome<Unit> {
        checked++
        return onCheck()
    }

    override suspend fun transcribe(audio: File, language: String?): Outcome<ServiceTranscript> {
        sent += Triple(audio.name, audio.exists(), language)
        return onTranscribe(audio)
    }
}
