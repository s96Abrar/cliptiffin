package app.cliptiffin.link

import app.cliptiffin.core.AppDispatchers
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Title and channel of a YouTube video, without the engine and without a key. TRD section 6.4. */
class OEmbedClient(client: OkHttpClient, private val dispatchers: AppDispatchers) {
    // newBuilder keeps the interceptors, so the tests' RouteToMockServer still works.
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .callTimeout(SECONDS, TimeUnit.SECONDS)
        .build()

    /** Null for any answer that isn't 200 with JSON. Throws IOException when there is no answer at all. */
    suspend fun details(canonicalUrl: String): BasicDetails? = withContext(dispatchers.io) {
        val address = ENDPOINT.newBuilder().addQueryParameter("format", "json").addQueryParameter("url", canonicalUrl).build()
        http.newCall(Request.Builder().url(address).build()).await().use { response ->
            if (response.code != 200) return@withContext null
            val source = response.body.source()
            // true: there is more than the limit, so this is no such answer
            if (source.request(MOST_BYTES + 1)) return@withContext null
            read(source.buffer.readUtf8(), canonicalUrl)
        }
    }

    private fun read(answer: String, canonicalUrl: String): BasicDetails? {
        val fields = try {
            Json.parseToJsonElement(answer) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return null
        return BasicDetails(fields["title"].text(), fields["author_name"].text(), pictures(canonicalUrl).firstOrNull())
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

    companion object {
        private val ENDPOINT = "https://www.youtube.com/oembed".toHttpUrl()
        private const val SECONDS = 10L
        private const val MOST_BYTES = 200_000L

        /** The video's pictures, best first. Not every video has the large one; the small one is always there. */
        fun pictures(canonicalUrl: String): List<String> {
            val id = canonicalUrl.toHttpUrlOrNull()?.queryParameter("v") ?: return emptyList()
            return listOf("hq720", "mqdefault").map { "https://i.ytimg.com/vi/$id/$it.jpg" }
        }
    }
}
