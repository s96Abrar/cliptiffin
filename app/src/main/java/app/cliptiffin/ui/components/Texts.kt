package app.cliptiffin.ui.components

import android.content.res.Resources
import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.Ready
import app.cliptiffin.data.ClipRow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun siteName(platform: Platform): String =
    stringResource(if (platform == Platform.YOUTUBE) R.string.site_youtube else R.string.site_facebook)

@Composable
fun kindName(type: JobType): String = stringResource(
    when (type) {
        JobType.VIDEO -> R.string.kind_video
        JobType.AUDIO -> R.string.kind_audio
        JobType.TRANSCRIPT -> R.string.kind_text
    },
)

/** "1080p", for a sentence or the box. The sheet has longer names. Not for Facebook, which has only two sizes. */
@get:StringRes
val VideoQuality.shortName: Int
    get() = when (this) {
        VideoQuality.BEST -> R.string.quality_short_1080
        VideoQuality.P720 -> R.string.quality_720
        VideoQuality.P480 -> R.string.quality_480
        VideoQuality.DATA_SAVER -> R.string.quality_short_360
    }

@DrawableRes
fun kindIcon(type: JobType): Int = when (type) {
    JobType.VIDEO -> R.drawable.ic_movie
    JobType.AUDIO -> R.drawable.ic_graphic_eq
    JobType.TRANSCRIPT -> R.drawable.ic_notes
}

/** The clip's own title. "Facebook reel" until there is one, and "Facebook reel, Mon 14:32" when none will come. */
@Composable
fun clipTitle(row: ClipRow): String {
    if (row.title != null) return row.title
    val kind = stringResource(if (row.platform == Platform.YOUTUBE) R.string.title_pending_youtube else R.string.title_pending_facebook)
    if (row.detailsPending) return kind
    val skeleton = if (DateFormat.is24HourFormat(LocalContext.current)) "EEEHm" else "EEEhm"
    val locale = LocalLocale.current.platformLocale
    val saved = remember(row.savedAt, skeleton, locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Instant.ofEpochMilli(row.savedAt).atZone(ZoneId.systemDefault()))
    }
    return stringResource(R.string.title_fallback, kind, saved)
}

/** Title and picture are on their way. Without the engine nobody looks for those of a Facebook video. */
val ClipRow.detailsExpected: Boolean get() = metaState == MetaState.PENDING && (platform == Platform.YOUTUBE || Ready.ENGINE)

/** There is nothing to show as a title yet. */
val ClipRow.detailsPending: Boolean get() = title == null && detailsExpected

/** Text from a site inside one of our sentences. Keeps an Arabic name from turning the sentence around. */
fun wrapped(text: String): String = BidiFormatter.getInstance().unicodeWrap(text)

/** 83_000 becomes "1:23", 3_723_000 becomes "1:02:03". Always left to right. */
fun clockText(ms: Long): String {
    val seconds = ms / 1000
    val text = if (seconds >= 3600) {
        "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }
    return BidiFormatter.getInstance().unicodeWrap(text, TextDirectionHeuristics.LTR)
}

/** What TalkBack says for a time: "1 minute 23 seconds". Seconds are left out from one hour. */
fun spokenTime(resources: Resources, ms: Long): String {
    val seconds = ms / 1000
    val hours = (seconds / 3600).toInt()
    val minutes = (seconds / 60 % 60).toInt()
    val rest = (seconds % 60).toInt()
    return buildList {
        if (hours > 0) add(resources.getQuantityString(R.plurals.a11y_hours, hours, hours))
        if (minutes > 0) add(resources.getQuantityString(R.plurals.a11y_minutes, minutes, minutes))
        if (hours == 0 && (rest > 0 || minutes == 0)) add(resources.getQuantityString(R.plurals.a11y_seconds, rest, rest))
    }.joinToString(" ")
}

/** "saved yesterday". [now] comes from the injected clock. */
fun savedText(resources: Resources, savedAt: Long, now: Long, zone: ZoneId, locale: Locale): String {
    val saved = Instant.ofEpochMilli(savedAt).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(saved, Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    return when {
        now - savedAt < 60_000 -> resources.getString(R.string.saved_just_now)
        days <= 0 -> resources.getString(R.string.saved_today)
        days == 1L -> resources.getString(R.string.saved_yesterday)
        days <= 6 -> resources.getString(R.string.saved_weekday, saved.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale))
        else -> resources.getString(R.string.saved_date, saved.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)))
    }
}
