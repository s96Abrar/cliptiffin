package app.cliptiffin.link

import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import java.net.URI
import java.net.URISyntaxException

internal val LINK_IN_TEXT = Regex(
    "https?://[^ \\t\\r\\n<>\"\\p{Z}]+" +
        "|(?<![A-Za-z0-9@./_-])(?:(?:www\\.|m\\.|music\\.|web\\.)?(?:youtube|facebook)\\.com|youtu\\.be|fb\\.watch)/[^ \\t\\r\\n<>\"\\p{Z}]+",
    RegexOption.IGNORE_CASE,
)

// Latin marks, then the Bengali and Arabic ones, then characters that nobody sees.
private const val TRAILING_JUNK = ".,;:!?)]}'\"\u2019\u201D" +
    "\u0964\u0965\u060C\u061B\u061F\u06D4" +
    "\u200B\u200C\u200D\u200E\u200F\u2060\uFEFF"
private val SCHEME = Regex("^https?://", RegexOption.IGNORE_CASE)
private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")
private val FACEBOOK_ID = Regex("[0-9]{1,30}")
private val SHARE_TOKEN = Regex("[A-Za-z0-9_-]{1,100}")
private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "web.youtube.com")
private val FACEBOOK_HOSTS = setOf("facebook.com", "www.facebook.com", "m.facebook.com", "music.facebook.com", "web.facebook.com")

/** Finds the first supported video link in shared text. TRD section 6.1. */
object LinkParser {
    fun parse(sharedText: String): Outcome<ParsedLink> {
        var worst: ErrorCode? = null
        for (match in LINK_IN_TEXT.findAll(sharedText.take(10_000))) {
            when (val answer = parseOne(match.value)) {
                is Outcome.Ok -> return answer
                is Outcome.Err -> if (worst == null || rank(answer.error.code) > rank(worst)) worst = answer.error.code
            }
        }
        return Outcome.Err(AppError(worst ?: ErrorCode.NO_LINK))
    }

    /** The most specific error wins: NOT_A_VIDEO over UNSUPPORTED_SITE over NO_LINK. */
    private fun rank(code: ErrorCode): Int = when (code) {
        ErrorCode.NOT_A_VIDEO -> 2
        ErrorCode.UNSUPPORTED_SITE -> 1
        else -> 0
    }

    private fun parseOne(piece: String): Outcome<ParsedLink> {
        val trimmed = piece.trimEnd { it in TRAILING_JUNK }
        val found = if (SCHEME.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
        val uri = try { URI(found) } catch (_: URISyntaxException) { return unsupported() }
        val host = uri.host?.lowercase() ?: return unsupported()
        // What is kept, exported and opened has no name, password or port in it.
        val address = found.replaceFirst("//${uri.rawAuthority}", "//${uri.host}")
        val parts = uri.rawPath.orEmpty().split("/").filter { it.isNotEmpty() }
        val query = uri.rawQuery
        return when {
            host == "youtu.be" -> youtube(parts.getOrNull(0), address)
            host in YOUTUBE_HOSTS -> youtubeOnSite(parts, query, address)
            host == "fb.watch" -> shareToken(parts.getOrNull(0), "https://fb.watch/", "/", address)
            host in FACEBOOK_HOSTS -> facebook(parts, query, address)
            else -> unsupported()
        }
    }

    private fun unsupported(): Outcome<ParsedLink> = Outcome.Err(AppError(ErrorCode.UNSUPPORTED_SITE))

    private fun notAVideo(): Outcome<ParsedLink> = Outcome.Err(AppError(ErrorCode.NOT_A_VIDEO))

    private fun youtube(id: String?, original: String): Outcome<ParsedLink> =
        if (id != null && YOUTUBE_ID.matches(id)) {
            Outcome.Ok(
                ParsedLink(
                    platform = Platform.YOUTUBE,
                    mediaKey = "yt:$id",
                    canonicalUrl = "https://www.youtube.com/watch?v=$id",
                    originalUrl = original,
                    needsResolve = false,
                ),
            )
        } else {
            notAVideo()
        }

    private fun youtubeOnSite(parts: List<String>, query: String?, original: String): Outcome<ParsedLink> =
        when (parts.getOrNull(0)) {
            "watch" -> youtube(queryValue(query, "v"), original)
            "shorts", "live", "embed" -> youtube(parts.getOrNull(1), original)
            else -> notAVideo()
        }

    /** The share token, for `share/TOKEN`, `share/r/TOKEN` and `share/v/TOKEN` on Facebook, and `fb.watch/TOKEN`. */
    private fun shareToken(token: String?, canonicalPrefix: String, canonicalSuffix: String, original: String): Outcome<ParsedLink> {
        if (token == null || !SHARE_TOKEN.matches(token)) return notAVideo()
        return Outcome.Ok(
            ParsedLink(
                platform = Platform.FACEBOOK,
                mediaKey = "fbshare:$token",
                canonicalUrl = "$canonicalPrefix$token$canonicalSuffix",
                originalUrl = original,
                needsResolve = true,
            ),
        )
    }

    private fun facebook(parts: List<String>, query: String?, original: String): Outcome<ParsedLink> {
        val first = parts.getOrNull(0)
        return when {
            first == "reel" -> facebookVideo(parts.getOrNull(1), original, "https://www.facebook.com/reel/")
            first == "watch" -> facebookVideo(queryValue(query, "v"), original, "https://www.facebook.com/watch/?v=")
            first == "share" -> when {
                parts.size == 2 -> shareToken(parts[1], "https://www.facebook.com/share/", "/", original)
                parts.size == 3 && (parts[1] == "r" || parts[1] == "v") ->
                    shareToken(parts[2], "https://www.facebook.com/share/${parts[1]}/", "/", original)
                else -> notAVideo()
            }
            parts.getOrNull(1) == "videos" && (parts.size == 3 || parts.size == 4) ->
                facebookVideo(parts.last(), original, "https://www.facebook.com/watch/?v=")
            else -> notAVideo()
        }
    }

    private fun facebookVideo(id: String?, original: String, canonicalPrefix: String): Outcome<ParsedLink> {
        if (id == null || !FACEBOOK_ID.matches(id)) return notAVideo()
        return Outcome.Ok(
            ParsedLink(
                platform = Platform.FACEBOOK,
                mediaKey = "fb:$id",
                canonicalUrl = "$canonicalPrefix$id",
                originalUrl = original,
                needsResolve = false,
            ),
        )
    }

    /** The value of one query parameter, or null. */
    private fun queryValue(query: String?, name: String): String? =
        query?.split("&")?.firstOrNull { it.substringBefore("=") == name }?.substringAfter("=", "")
}
