package app.cliptiffin.engine

import app.cliptiffin.core.ErrorCode

/** Turns what the engine wrote about a failure into a code. The first rule that fits counts (TRD §8.5). Pure Kotlin. */
object YtDlpErrorMapper {

    private val rules: List<Pair<Regex, ErrorCode>> = listOf(
        "no space left on device|errno 28" to ErrorCode.STORAGE_FULL,
        "cannot link executable|ffmpeg exited|ffmpeg is not installed|postprocessing:" to ErrorCode.MERGE_FAILED,
        "not a bot|captcha challenge" to ErrorCode.BOT_CHECK,
        "rate-limited" to ErrorCode.RATE_LIMITED,
        "confirm your age|age-restricted" to ErrorCode.AGE_RESTRICTED,
        "not made this video available in your country|not available (in|from) your (country|location|region)|geo.?restrict"
            to ErrorCode.GEO_BLOCKED,
        "live event will begin|premieres in|live stream recording is not available" to ErrorCode.LIVE_NOT_SUPPORTED,
        "private video|video is private|video unavailable|has been removed|facebook said:|content isn.t available|no longer available"
            to ErrorCode.PRIVATE_OR_REMOVED,
        "registered users|without being logged-in|login required|log in to|requires authentication|members-only"
            to ErrorCode.LOGIN_REQUIRED,
        "http error 429|too many requests" to ErrorCode.RATE_LIMITED,
        "no address associated|name resolution|timed out|network is unreachable|no route to host" +
            "|connection (reset|refused|aborted)|closed connection without response|[0-9]+ bytes read" +
            "|errno (7|101|104|110|111|113)\\b" to ErrorCode.OFFLINE,
        "http error 403|please report this issue|confirm you are on the latest version" to ErrorCode.EXTRACTOR_OUTDATED,
        "requested format is not available" to ErrorCode.FORMAT_UNAVAILABLE,
        "zipimport|can't find '__main__'|bad magic number" to ErrorCode.EXTRACTOR_OUTDATED,
    ).map { (pattern, code) -> Regex(pattern) to code }

    fun map(stderr: String): ErrorCode {
        val (warnings, errors) = stderr.lowercase().lines().partition { it.startsWith("warning") }
        val text = errors.joinToString("\n")
        if (warnings.any { "n challenge solving failed" in it } && "requested format" in text) return ErrorCode.EXTRACTOR_OUTDATED
        val code = rules.firstOrNull { (pattern, _) -> pattern.containsMatchIn(text) }?.second ?: ErrorCode.UNKNOWN
        // A site that limits this phone calls public videos unavailable too. One that is really gone says so again later.
        val isLimited = warnings.any { "http error 429" in it }
        return if (code == ErrorCode.PRIVATE_OR_REMOVED && isLimited) ErrorCode.RATE_LIMITED else code
    }
}
