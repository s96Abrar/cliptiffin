package app.cliptiffin.transcript

import app.cliptiffin.core.Outcome
import java.io.File

/** [language] is a code such as "bn", or null when the service names one that nobody knows. */
data class ServiceTranscript(val language: String?, val segments: List<Segment>)

/** Something on the internet that writes down what is said. Never asked before the owner agreed to it by name. */
interface TranscriptService {
    /** The only request before the owner agrees. It carries the key and nothing else. */
    suspend fun checkKey(key: String): Outcome<Unit>

    /**
     * With the stored key. [language]: a code, or null to let the service find out. Once all of [audio] has gone out, an
     * empty file named [SENT] stands beside it, so that a job that is cut off then doesn't send it a second time.
     */
    suspend fun transcribe(audio: File, language: String?): Outcome<ServiceTranscript>

    companion object {
        const val SENT = "sent"
    }
}
