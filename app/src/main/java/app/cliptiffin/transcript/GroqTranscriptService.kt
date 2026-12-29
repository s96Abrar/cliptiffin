package app.cliptiffin.transcript

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import okio.BufferedSink

/**
 * Groq (TRD section 9.3). The key goes to api.groq.com and to no other host: redirects are not followed. The sound is always
 * called audio.m4a, and nothing about the clip is sent. No answer of the service ends up in a log or a message.
 */
class GroqTranscriptService(
    client: OkHttpClient,
    private val keys: ServiceKeyStore,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    /** How long the service may think before its answer begins. Tests can't wait that long. */
    answerMs: Long = 120_000,
) : TranscriptService {
    // newBuilder keeps the interceptors, so the tests' RouteToMockServer still works.
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        // No connection is kept: one that has died meanwhile would swallow a request.
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(CONNECT_SECONDS * 2, TimeUnit.SECONDS)
        .readTimeout(answerMs, TimeUnit.MILLISECONDS)
        .callTimeout(CALL_MINUTES, TimeUnit.MINUTES)
        .build()
    private val quick = http.newBuilder().callTimeout(CONNECT_SECONDS * 2, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkKey(key: String): Outcome<Unit> {
        if (!ServiceKey.looksRight(key)) return failed(ErrorCode.SERVICE_KEY_REJECTED)
        val request = Request.Builder().url(MODELS).header(AUTHORIZATION, "Bearer $key").build()
        return withContext(dispatchers.io) {
            try {
                quick.ask(request) { if (it.code == 200) Outcome.Ok(Unit) else refused(it) }
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                failed(ErrorCode.OFFLINE)
            }
        }
    }

    override suspend fun transcribe(audio: File, language: String?): Outcome<ServiceTranscript> = withContext(dispatchers.io) {
        val key = keys.read() ?: return@withContext failed(ErrorCode.SERVICE_KEY_NEEDED)
        if (audio.length() > MOST_BYTES) return@withContext failed(ErrorCode.TOO_LONG)
        var answer = send(audio, language, key)
        // Once more, but only when not a byte got out: the service counts every request.
        if (answer is Sent.Nothing) answer = send(audio, language, key)
        when (answer) {
            is Sent.Answer -> answer.outcome
            // It has everything and may be working on it. Asking again by itself would use up the free allowance.
            Sent.Everything -> failed(ErrorCode.TRANSCRIBE_FAILED)
            Sent.Nothing, Sent.Part -> failed(ErrorCode.OFFLINE)
        }
    }

    private sealed interface Sent {
        class Answer(val outcome: Outcome<ServiceTranscript>) : Sent
        data object Nothing : Sent
        data object Part : Sent
        data object Everything : Sent
    }

    private suspend fun send(audio: File, language: String?, key: String): Sent {
        val body = WatchedBody(
            MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", "audio.m4a", audio.asRequestBody("audio/mp4".toMediaType()))
                .addFormDataPart("model", MODEL)
                .addFormDataPart("response_format", "verbose_json")
                .addFormDataPart("timestamp_granularities[]", "segment")
                .apply { if (language != null) addFormDataPart("language", language.substringBefore('-')) }
                .build(),
        ) {
            // Written down before the answer: the app can be killed while it waits.
            runCatching { File(audio.parentFile, TranscriptService.SENT).createNewFile() }
        }
        val request = Request.Builder().url(TRANSCRIPTIONS).header(AUTHORIZATION, "Bearer $key").post(body).build()
        return try {
            Sent.Answer(http.ask(request, ::read))
        } catch (_: IOException) {
            // A cancelled call ends like this too, and is never an error.
            currentCoroutineContext().ensureActive()
            if (body.done) Sent.Everything else if (body.begun) Sent.Part else Sent.Nothing
        }
    }

    /** Knows how far it got. One shot: OkHttp then never sends it a second time by itself. */
    private class WatchedBody(private val real: RequestBody, private val whenDone: () -> Unit) : RequestBody() {
        @Volatile var begun = false
        @Volatile var done = false
        override fun contentType() = real.contentType()
        override fun contentLength() = real.contentLength()
        override fun isOneShot() = true
        override fun writeTo(sink: BufferedSink) {
            begun = true
            real.writeTo(sink)
            sink.flush()
            done = true
            whenDone()
        }
    }

    /** [read] runs inside the call, so cancelling stops it at any point: connecting, sending, waiting, and an answer that never ends. */
    private suspend fun <T> OkHttpClient.ask(request: Request, read: (Response) -> T): T = suspendCancellableCoroutine { waiting ->
        val call = newCall(request)
        waiting.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) {
                val result = runCatching { response.use(read) }
                // OkHttp would close the app for anything but an IOException. The words of others are dropped.
                result.fold({ waiting.resume(it) }) { waiting.resumeWithException(if (it is IOException) it else IOException()) }
            }
        })
    }

    // --- The answer ---

    @Serializable private class Answer(val segments: List<Line>, val language: String? = null)
    @Serializable private class Line(val start: Double, val end: Double, val text: String)

    private fun read(response: Response): Outcome<ServiceTranscript> {
        if (response.code != 200) return refused(response)
        val source = response.body.source()
        // true: there is more than the limit, so this is no such answer
        if (source.request(MOST_ANSWER_BYTES + 1)) return failed(ErrorCode.TRANSCRIBE_FAILED)
        val answer = try {
            json.decodeFromString<Answer>(source.buffer.readUtf8())
        } catch (_: IllegalArgumentException) {                         // SerializationException is one
            return failed(ErrorCode.TRANSCRIBE_FAILED)
        }
        val lines = tidied(answer.segments.map { Segment(ms(it.start), ms(it.end).coerceAtLeast(ms(it.start)), it.text) }.sortedBy { it.startMs })
        return if (lines.isEmpty()) failed(ErrorCode.NO_SPEECH) else Outcome.Ok(ServiceTranscript(codeOf(answer.language), lines))
    }

    private fun ms(seconds: Double) = (seconds.coerceIn(0.0, LONGEST_SECONDS) * 1000).roundToLong()

    private fun refused(response: Response): Outcome.Err {
        val code = when (response.code) {
            401, 403 -> ErrorCode.SERVICE_KEY_REJECTED
            413 -> ErrorCode.TOO_LONG
            429 -> return Outcome.Err(AppError(ErrorCode.SERVICE_LIMIT, retryAtMs = clock.now() + pause(response)))
            else -> ErrorCode.TRANSCRIBE_FAILED
        }
        // The number only: the words of the service can name the owner's account.
        return Outcome.Err(AppError(code, detail = "api.groq.com: HTTP ${response.code}"))
    }

    /** `Retry-After` is a number of seconds or a date. An hour when it is missing or makes no sense, and a day at most. */
    private fun pause(response: Response): Long {
        val asked = response.header("Retry-After")?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { ceil(it * 1000).toLong() }
            ?: response.headers.getDate("Retry-After")?.let { it.time - clock.now() }
        return asked?.takeIf { it > 0 }?.coerceAtMost(DAY_MS) ?: HOUR_MS
    }

    private fun failed(code: ErrorCode) = Outcome.Err(AppError(code))

    companion object {
        /** Under the limit of a free account, with room for the rest of the request. Spike SP-3 checks the real one. */
        const val MOST_BYTES = 24_000_000L
        private val MODELS = "https://api.groq.com/openai/v1/models".toHttpUrl()
        private val TRANSCRIPTIONS = "https://api.groq.com/openai/v1/audio/transcriptions".toHttpUrl()
        private const val MODEL = "whisper-large-v3-turbo"
        private const val AUTHORIZATION = "Authorization"
        private const val CONNECT_SECONDS = 15L
        private const val CALL_MINUTES = 10L
        private const val MOST_ANSWER_BYTES = 8_000_000L
        private const val LONGEST_SECONDS = 360_000.0
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24 * HOUR_MS

        /** Names of the speech model that Android spells in another way. */
        private val OTHER_NAMES = mapOf(
            "bengali" to "bn", "myanmar" to "my", "nynorsk" to "nn", "haitian creole" to "ht", "tagalog" to "tl", "cantonese" to "yue", "hawaiian" to "haw",
        )

        /** The service says "English" where the rest of the app says "en". Null when it is neither. */
        internal fun codeOf(name: String?): String? {
            val wanted = name?.trim()?.lowercase(Locale.ROOT)?.ifEmpty { null } ?: return null
            return OTHER_NAMES[wanted] ?: Locale.getISOLanguages().firstOrNull { it == wanted || Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT) == wanted }
        }
    }
}
