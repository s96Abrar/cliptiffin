package app.cliptiffin.engine

import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.link.await
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * An update that didn't happen. [isAnswer] is true when the release itself was refused: asking again within the day would
 * fetch the same files for nothing. False: no connection, or GitHub is busy.
 */
internal class UpdateRefused(val code: ErrorCode, val isAnswer: Boolean) : IOException()

/**
 * yt-dlp's releases on GitHub. Only the hosts of NET-4 are asked, also after a redirect. Addresses are built from the
 * version number, never taken from an answer. Call everything on the IO dispatcher.
 */
class EngineReleases(
    client: OkHttpClient,
    private val clock: Clock,
    private val isSigned: (sums: ByteArray, signature: ByteArray) -> Boolean = ReleaseVerifier::verify,
) {
    // newBuilder keeps the interceptors, so the tests' RouteToMockServer still works.
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .callTimeout(CALL_MINUTES, TimeUnit.MINUTES)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    /** The highest finished release that is at least [minAgeMs] old, or null. */
    suspend fun newest(minAgeMs: Long): String? {
        val answer = try {
            get(LIST.toHttpUrl()) { it.readAtMost(MAX_LIST) }
        } catch (e: UpdateRefused) {
            // GitHub answers 60 questions an hour for each address, and a mobile network puts thousands behind one.
            // Its web page has no such limit but doesn't tell the date, so it helps only when the age doesn't matter.
            if (e.code != ErrorCode.RATE_LIMITED || minAgeMs > 0) throw e
            return newestFromPage() ?: throw e
        }
        val releases = try {
            json.decodeFromString<List<Release>>(answer.decodeToString())
        } catch (_: SerializationException) {
            throw UpdateRefused(ErrorCode.UNKNOWN, isAnswer = false)
        }
        return releases
            .filter { !it.draft && !it.prerelease && VERSION.matches(it.tag) && it.assets.map(Asset::name).containsAll(FILES) }
            .filter { minAgeMs <= 0 || it.ageAt(clock.now()) >= minAgeMs }
            .map { it.tag }
            .maxWithOrNull(ReleaseVerifier::compareVersions)
    }

    /** `…/releases/latest` sends on to `…/releases/tag/<version>`. Null when it does anything else. */
    private suspend fun newestFromPage(): String? = ask("$PROJECT/releases/latest".toHttpUrl()).use { response ->
        response.header("Location")?.substringAfterLast("/tag/", "")?.takeIf(VERSION::matches)
    }

    /** Writes the engine of [version] into [target]. Its signature and its hash are right, or this throws. */
    suspend fun fetch(version: String, target: File) {
        require(VERSION.matches(version))
        val folder = "$PROJECT/releases/download/$version"
        val sums = get("$folder/$SUMS".toHttpUrl()) { it.readAtMost(MAX_TEXT) }
        val signature = get("$folder/$SIGNATURE".toHttpUrl()) { it.readAtMost(MAX_TEXT) }
        // Before the engine itself: whatever isn't signed costs no more than these two small files.
        if (!isSigned(sums, signature)) throw refused()
        val wanted = ReleaseVerifier.sha256For(sums, ENGINE) ?: throw refused()
        get("$folder/$ENGINE".toHttpUrl()) { it.writeAtMost(MAX_ENGINE, target) }
        // The file is read back, so this also finds what the disk made of it.
        if (sha256(target) != wanted) throw refused()
    }

    /** Follows redirects by hand and gives the body of a good answer to [read], which may block. */
    private suspend fun <T> get(start: HttpUrl, read: (Response) -> T): T {
        var address = start
        repeat(MAX_REQUESTS) {
            ask(address).use { response ->
                when (response.code) {
                    200 -> return runInterruptible { read(response) }
                    in REDIRECTS -> address = response.header("Location")?.let(address::resolve) ?: throw refused()
                    403, 429 -> throw UpdateRefused(ErrorCode.RATE_LIMITED, isAnswer = false)
                    404 -> throw refused()
                    else -> throw UpdateRefused(ErrorCode.OFFLINE, isAnswer = false)
                }
            }
        }
        throw refused()
    }

    private suspend fun ask(address: HttpUrl): Response {
        val allowed = address.isHttps && address.port == 443 && address.host in HOSTS &&
            address.username.isEmpty() && address.password.isEmpty()
        if (!allowed) throw refused()
        return http.newCall(Request.Builder().url(address).build()).await()
    }

    private fun Response.readAtMost(limit: Long): ByteArray {
        val source = body.source()
        if (source.request(limit + 1)) throw refused()
        return source.readByteArray()
    }

    private fun Response.writeAtMost(limit: Long, target: File) {
        if (body.contentLength() > limit) throw refused()
        FileOutputStream(target).use { out ->
            val input = body.byteStream()
            val buffer = ByteArray(65_536)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > limit) throw refused()
                out.write(buffer, 0, count)
            }
            out.fd.sync()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65_536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHexString()
    }

    private fun refused() = UpdateRefused(ErrorCode.UNKNOWN, isAnswer = true)

    @Serializable
    private class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        @SerialName("published_at") val publishedAt: String? = null,
        val assets: List<Asset> = emptyList(),
    ) {
        /** Unknown or in the future counts as brand new. */
        fun ageAt(now: Long): Long = try {
            now - Instant.parse(publishedAt.orEmpty()).toEpochMilli()
        } catch (_: DateTimeParseException) {
            0
        }
    }

    @Serializable
    private class Asset(val name: String)

    internal companion object {
        const val LIST = "https://api.github.com/repos/yt-dlp/yt-dlp/releases?per_page=10"
        const val PROJECT = "https://github.com/yt-dlp/yt-dlp"
        const val ENGINE = "yt-dlp"
        const val SUMS = "SHA2-256SUMS"
        const val SIGNATURE = "SHA2-256SUMS.sig"
        val FILES = listOf(ENGINE, SUMS, SIGNATURE)

        /** Digits written out: on Android `\d` also matches other scripts. */
        val VERSION = Regex("[0-9]{4}\\.[0-9]{1,2}\\.[0-9]{1,2}(\\.[0-9]{1,6})?")

        private val HOSTS =
            setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
        private const val MAX_REQUESTS = 5
        private const val CALL_MINUTES = 5L
        private const val MAX_LIST = 4_000_000L
        private const val MAX_TEXT = 65_536L
        private const val MAX_ENGINE = 20_000_000L
    }
}
