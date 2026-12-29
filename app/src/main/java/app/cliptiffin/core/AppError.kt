package app.cliptiffin.core

data class AppError(
    val code: ErrorCode,
    val detail: String? = null,       // redacted text for "Copy details"; never stored
    val retryAtMs: Long? = null,      // when "Try again" becomes useful
    val bytesNeeded: Long? = null,    // STORAGE_FULL: how much more space is needed
)
enum class RetryPolicy { AUTO, LATER, AFTER_FIX, UPDATE_ENGINE, MANUAL, NEVER }

enum class ErrorCode(val retry: RetryPolicy) {
    NO_LINK(RetryPolicy.NEVER), UNSUPPORTED_SITE(RetryPolicy.NEVER), NOT_A_VIDEO(RetryPolicy.NEVER),
    OFFLINE(RetryPolicy.AUTO), LOGIN_REQUIRED(RetryPolicy.NEVER), PRIVATE_OR_REMOVED(RetryPolicy.NEVER),
    AGE_RESTRICTED(RetryPolicy.NEVER), GEO_BLOCKED(RetryPolicy.NEVER), BOT_CHECK(RetryPolicy.LATER),
    RATE_LIMITED(RetryPolicy.LATER), LIVE_NOT_SUPPORTED(RetryPolicy.LATER),
    FORMAT_UNAVAILABLE(RetryPolicy.UPDATE_ENGINE), EXTRACTOR_OUTDATED(RetryPolicy.UPDATE_ENGINE),
    ENGINE_NOT_READY(RetryPolicy.MANUAL), STORAGE_FULL(RetryPolicy.AFTER_FIX), MERGE_FAILED(RetryPolicy.MANUAL),
    SERVICE_KEY_NEEDED(RetryPolicy.AFTER_FIX), SERVICE_KEY_REJECTED(RetryPolicy.AFTER_FIX),
    SERVICE_LIMIT(RetryPolicy.LATER), TOO_LONG(RetryPolicy.NEVER), NO_SPEECH(RetryPolicy.NEVER),
    TRANSCRIBE_FAILED(RetryPolicy.MANUAL), BAD_FILE(RetryPolicy.NEVER), BAD_LIBRARY_FILE(RetryPolicy.NEVER),
    DELETE_FAILED(RetryPolicy.MANUAL), CANCELLED(RetryPolicy.MANUAL), UNKNOWN(RetryPolicy.MANUAL)
}
