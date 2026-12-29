package app.cliptiffin.link

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Finds the video behind a Facebook share link by following its redirects by hand. TRD §6.2. */
class LinkResolver(client: OkHttpClient, private val dispatchers: AppDispatchers) {
    // newBuilder keeps the interceptors, so the tests' RouteToMockServer still works.
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .callTimeout(REQUEST_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend fun resolve(link: ParsedLink): Outcome<ParsedLink> = withContext(dispatchers.io) {
        if (!link.needsResolve) return@withContext Outcome.Ok(link)
        var address = link.canonicalUrl.toHttpUrlOrNull()
        repeat(MAX_REQUESTS) {
            val asked = address?.takeIf(::mayAsk) ?: return@withContext failed(ErrorCode.UNKNOWN)
            val answer = try { ask(asked) } catch (_: IOException) { return@withContext failed(ErrorCode.OFFLINE) }
            if (answer.status == 429) return@withContext failed(ErrorCode.RATE_LIMITED)
            if (answer.status !in REDIRECTS || answer.location == null) return@withContext failed(ErrorCode.UNKNOWN)
            // Resolved against the address asked for, never response.request.url: a test may have routed that elsewhere.
            val next = asked.resolve(answer.location)?.takeIf(::mayAsk) ?: return@withContext failed(ErrorCode.UNKNOWN)
            if (next.pathSegments.first() in SIGN_IN) {
                val video = next.queryParameter("next")?.let(::videoIn) ?: return@withContext failed(ErrorCode.LOGIN_REQUIRED)
                return@withContext Outcome.Ok(video.copy(originalUrl = link.originalUrl))
            }
            videoIn(next.toString())?.let { return@withContext Outcome.Ok(it.copy(originalUrl = link.originalUrl)) }
            address = next
        }
        failed(ErrorCode.UNKNOWN)
    }

    private class Answer(val status: Int, val location: String?)

    private suspend fun ask(address: HttpUrl): Answer {
        val call = http.newCall(Request.Builder().url(address).build())
        val response = call.await()
        val answer = Answer(response.code, response.header("Location"))
        // Cancel first: closing alone would read on for up to 100 ms to save the connection.
        call.cancel()
        response.close()
        return answer
    }

    private fun mayAsk(url: HttpUrl) =
        url.isHttps && url.port == 443 && url.host in HOSTS && url.username.isEmpty() && url.password.isEmpty()

    private fun videoIn(address: String): ParsedLink? =
        (LinkParser.parse(address) as? Outcome.Ok)?.value?.takeIf { it.platform == Platform.FACEBOOK && !it.needsResolve }

    private fun failed(code: ErrorCode) = Outcome.Err(AppError(code))

    private companion object {
        const val MAX_REQUESTS = 5
        const val REQUEST_SECONDS = 10L
        val HOSTS = setOf("www.facebook.com", "m.facebook.com", "web.facebook.com", "facebook.com", "fb.watch")
        val SIGN_IN = setOf("login", "login.php")
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}
