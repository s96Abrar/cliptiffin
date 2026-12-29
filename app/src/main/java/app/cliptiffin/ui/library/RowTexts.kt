package app.cliptiffin.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.cliptiffin.R
import app.cliptiffin.core.Clock
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.ui.components.clockText
import app.cliptiffin.ui.components.detailsPending
import app.cliptiffin.ui.components.playable
import app.cliptiffin.ui.components.savedText
import app.cliptiffin.ui.components.siteName
import java.time.ZoneId

/** The last line of a row: where the owner stopped, what is still missing, or when the clip was saved. */
@Composable
fun rowLine(row: ClipRow, now: Long, offline: Boolean): String = when {
    row.watchState == WatchState.WATCHING -> startedLine(row)
    row.detailsPending -> stringResource(if (offline) R.string.lib_details_offline else R.string.save_pending)
    else -> savedLine(row, now)
}

/** "Stopped at 7:58" is only true for the copy on this phone. */
@Composable
fun startedLine(row: ClipRow): String =
    if (row.playable && row.positionMs > 0) stringResource(R.string.meta_stopped_at, clockText(row.positionMs)) else stringResource(R.string.meta_opened_in, siteName(row.platform))

/** "YouTube, saved yesterday" */
@Composable
fun savedLine(row: ClipRow, now: Long): String {
    val resources = LocalResources.current
    val locale = LocalLocale.current.platformLocale
    val saved = remember(row.savedAt, now, locale, resources) { savedText(resources, row.savedAt, now, ZoneId.systemDefault(), locale) }
    return stringResource(R.string.meta_site_when, siteName(row.platform), saved)
}

/** The time the screen was last looked at. "Saved just now" needs no ticking clock. */
@Composable
fun rememberNow(clock: Clock, vararg keys: Any?): Long {
    var now by remember(clock, *keys) { mutableLongStateOf(clock.now()) }
    LifecycleResumeEffect(clock) {
        now = clock.now()
        onPauseOrDispose { }
    }
    return now
}
