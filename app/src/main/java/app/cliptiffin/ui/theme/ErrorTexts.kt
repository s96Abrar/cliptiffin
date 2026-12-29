package app.cliptiffin.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Ready

/** What a button under an error does. The screen decides how. */
enum class ErrorAction(@param:StringRes val label: Int) {
    CLOSE(R.string.action_close),
    TRY_NOW(R.string.action_try_now),
    TRY_AGAIN(R.string.action_try_again),
    /** Clears the error, resolves the link and fetches the details again. Never a download. */
    CHECK_AGAIN(R.string.action_check_again),
    /** Looks for a new engine. */
    CHECK_NOW(R.string.action_check_now),
    /** The label needs the site's name. */
    CHECK_IN_SITE(R.string.action_check_in),
    /** The label needs the site's name. */
    WATCH_IN_SITE(R.string.action_watch_in),
    DELETE_CLIP(R.string.action_delete_clip),
    CHOOSE_QUALITY(R.string.action_choose_quality),
    FREE_UP_SPACE(R.string.action_free_up_space),
    SET_UP_TEXT(R.string.slot_finish_setup),
    CHECK_CODE(R.string.action_check_code),
    PASTE_TEXT(R.string.action_paste_text),
    CHOOSE_ANOTHER(R.string.action_choose_another),
    COPY_DETAILS(R.string.action_copy_details),
}

@Immutable
data class ErrorTexts(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int?,
    /** The second line of a compartment, and the reason TalkBack gives. */
    @param:StringRes val short: Int?,
    val actions: List<ErrorAction>,
)

private fun texts(title: Int, body: Int?, short: Int?, vararg actions: ErrorAction) = ErrorTexts(title, body, short, actions.toList())

/** Design brief section 7. No else: a new code doesn't compile until it has its words. */
fun ErrorCode.texts(): ErrorTexts = when (this) {
    ErrorCode.NO_LINK -> texts(R.string.err_no_link_title, R.string.err_no_link_body, null, ErrorAction.CLOSE)
    ErrorCode.UNSUPPORTED_SITE -> texts(R.string.err_unsupported_site_title, R.string.err_unsupported_site_body, null, ErrorAction.CLOSE)
    ErrorCode.NOT_A_VIDEO -> texts(R.string.err_not_a_video_title, R.string.err_not_a_video_body, null, ErrorAction.CLOSE)
    ErrorCode.OFFLINE -> texts(R.string.err_offline_title, R.string.err_offline_body, R.string.err_offline_short, ErrorAction.TRY_NOW)
    ErrorCode.LOGIN_REQUIRED -> texts(R.string.err_login_required_title, R.string.err_login_required_body, R.string.err_login_required_short, ErrorAction.CHECK_AGAIN)
    ErrorCode.PRIVATE_OR_REMOVED -> texts(R.string.err_private_or_removed_title, R.string.err_private_or_removed_body, R.string.err_private_or_removed_short, ErrorAction.CHECK_IN_SITE, ErrorAction.DELETE_CLIP)
    ErrorCode.AGE_RESTRICTED -> texts(R.string.err_age_restricted_title, R.string.err_age_restricted_body, R.string.err_age_restricted_short)
    ErrorCode.GEO_BLOCKED -> texts(R.string.err_geo_blocked_title, R.string.err_geo_blocked_body, R.string.err_geo_blocked_short)
    ErrorCode.BOT_CHECK -> texts(R.string.err_bot_check_title, R.string.err_bot_check_body, R.string.err_bot_check_short, ErrorAction.TRY_AGAIN)
    ErrorCode.RATE_LIMITED -> texts(R.string.err_rate_limited_title, R.string.err_rate_limited_body, R.string.err_rate_limited_short, ErrorAction.TRY_AGAIN)
    ErrorCode.LIVE_NOT_SUPPORTED -> texts(R.string.err_live_not_supported_title, R.string.err_live_not_supported_body, R.string.err_live_not_supported_short, ErrorAction.TRY_AGAIN)
    ErrorCode.FORMAT_UNAVAILABLE -> texts(R.string.err_format_unavailable_title, R.string.err_format_unavailable_body, R.string.err_format_unavailable_short, ErrorAction.CHOOSE_QUALITY)
    ErrorCode.EXTRACTOR_OUTDATED -> texts(R.string.err_extractor_outdated_title, R.string.err_extractor_outdated_body, R.string.err_extractor_outdated_short, ErrorAction.CHECK_NOW, ErrorAction.WATCH_IN_SITE)
    ErrorCode.ENGINE_NOT_READY -> texts(R.string.err_engine_not_ready_title, R.string.err_engine_not_ready_body, R.string.err_engine_not_ready_short, ErrorAction.TRY_AGAIN)
    ErrorCode.STORAGE_FULL -> texts(R.string.err_storage_full_title, R.string.err_storage_full_body, R.string.err_storage_full_short, ErrorAction.FREE_UP_SPACE)
    ErrorCode.MERGE_FAILED -> texts(R.string.err_merge_failed_title, R.string.err_merge_failed_body, R.string.err_merge_failed_short, ErrorAction.CHOOSE_QUALITY)
    ErrorCode.SERVICE_KEY_NEEDED -> texts(R.string.err_service_key_needed_title, R.string.err_service_key_needed_body, R.string.err_service_key_needed_short, ErrorAction.SET_UP_TEXT)
    ErrorCode.SERVICE_KEY_REJECTED -> texts(R.string.err_service_key_rejected_title, R.string.err_service_key_rejected_body, R.string.err_service_key_rejected_short, ErrorAction.CHECK_CODE, ErrorAction.PASTE_TEXT)
    ErrorCode.SERVICE_LIMIT -> texts(R.string.err_service_limit_title, R.string.err_service_limit_body, R.string.err_service_limit_short, ErrorAction.TRY_AGAIN, ErrorAction.PASTE_TEXT)
    ErrorCode.TOO_LONG -> texts(R.string.err_too_long_title, R.string.err_too_long_body, R.string.err_too_long_short, ErrorAction.PASTE_TEXT)
    ErrorCode.NO_SPEECH -> texts(R.string.err_no_speech_title, R.string.err_no_speech_body, R.string.err_no_speech_short, ErrorAction.PASTE_TEXT)
    ErrorCode.TRANSCRIBE_FAILED -> texts(R.string.err_transcribe_failed_title, R.string.err_transcribe_failed_body, R.string.err_transcribe_failed_short, ErrorAction.TRY_AGAIN, ErrorAction.PASTE_TEXT)
    ErrorCode.BAD_FILE -> texts(R.string.err_bad_file_title, R.string.err_bad_file_body, null, ErrorAction.CHOOSE_ANOTHER)
    ErrorCode.BAD_LIBRARY_FILE -> texts(R.string.err_bad_library_file_title, R.string.err_bad_library_file_body, null, ErrorAction.CHOOSE_ANOTHER)
    ErrorCode.DELETE_FAILED -> texts(R.string.err_delete_failed_title, R.string.err_delete_failed_body, null, ErrorAction.TRY_AGAIN)
    ErrorCode.CANCELLED -> texts(R.string.err_cancelled_title, null, R.string.err_cancelled_short)
    ErrorCode.UNKNOWN -> texts(R.string.err_unknown_title, R.string.err_unknown_body, R.string.err_unknown_short, ErrorAction.TRY_AGAIN, ErrorAction.COPY_DETAILS)
}

/**
 * The actions for a job that failed. Audio has no quality to choose, and until the storage page is there (phase 9)
 * "Free up space" would leave a full phone's job without any way on: both become "Try again".
 */
fun ErrorCode.jobActions(type: JobType): List<ErrorAction> = texts().actions.map { action ->
    val cannot = action == ErrorAction.CHOOSE_QUALITY && type != JobType.VIDEO || action == ErrorAction.FREE_UP_SPACE && !Ready.STORAGE
    if (cannot) ErrorAction.TRY_AGAIN else action
}

/** Fills in the title. [site] is "YouTube" or "Facebook". */
@Composable
fun errorTitle(code: ErrorCode, site: String): String = stringResource(code.texts().title, site)

/** Fills in the body, or gives null for a code without one. [time] is a clock time, [size] a file size. */
@Composable
fun errorBody(code: ErrorCode, site: String, time: String = "", size: String? = null): String? = when (code) {
    ErrorCode.STORAGE_FULL -> if (size == null) stringResource(R.string.err_storage_full_unknown) else stringResource(R.string.err_storage_full_body, size)
    ErrorCode.SERVICE_LIMIT -> stringResource(R.string.err_service_limit_body, time)
    else -> code.texts().body?.let { stringResource(it, site, time) }
}

/** The short form for a compartment and for TalkBack. */
@Composable
fun errorShort(code: ErrorCode, site: String, time: String = ""): String = when (code) {
    ErrorCode.SERVICE_LIMIT -> stringResource(R.string.err_service_limit_short, time)
    else -> stringResource(code.texts().short ?: R.string.err_unknown_short, site, time)
}

@Composable
fun ErrorAction.text(site: String): String = stringResource(label, site)
