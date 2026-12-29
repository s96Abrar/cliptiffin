package app.cliptiffin.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.cliptiffin.R
import app.cliptiffin.core.WatchState

/** Not watched, Watching, Watched. TalkBack hears "Watching" as the name of the group. */
@Composable
fun StatusControl(state: WatchState, onChange: (WatchState) -> Unit, modifier: Modifier = Modifier) {
    val heading = stringResource(R.string.clip_status_heading)
    ChoiceGroup(
        options = WatchState.entries,
        selected = state,
        onSelect = onChange,
        label = { stringResource(statusText(it)) },
        modifier = modifier.semantics { contentDescription = heading },
    )
}

fun statusText(state: WatchState): Int = when (state) {
    WatchState.NOT_WATCHED -> R.string.status_not_watched
    WatchState.WATCHING -> R.string.status_watching
    WatchState.WATCHED -> R.string.status_watched
}
