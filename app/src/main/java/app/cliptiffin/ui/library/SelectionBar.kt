package app.cliptiffin.ui.library

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Ready
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

class SelectionActions(
    val onGet: (JobType) -> Unit = {},
    val onWatched: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onCopyLink: () -> Unit = {},
    val onRename: () -> Unit = {},
    val onShare: () -> Unit = {},
)

/** Stands where the navigation bar was while clips are selected. [one]: exactly one, so More has something to offer. */
@Composable
fun SelectionBar(one: Boolean, actions: SelectionActions, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.clipColors.raised)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .heightIn(min = Sizes.navigationBar),
        Arrangement.SpaceAround,
        Alignment.CenterVertically,
    ) {
        if (Ready.DOWNLOADS) {
            BarButton(R.drawable.ic_movie, stringResource(R.string.action_get_video), { actions.onGet(JobType.VIDEO) }, Modifier.weight(1f))
            BarButton(R.drawable.ic_graphic_eq, stringResource(R.string.action_get_audio), { actions.onGet(JobType.AUDIO) }, Modifier.weight(1f))
        }
        BarButton(R.drawable.ic_check, stringResource(R.string.select_watched), actions.onWatched, Modifier.weight(1f))
        BarButton(R.drawable.ic_delete, stringResource(R.string.select_delete), actions.onDelete, Modifier.weight(1f))
        if (one) {
            Box(Modifier.weight(1f)) {
                var open by remember { mutableStateOf(false) }
                BarButton(R.drawable.ic_more_vert, stringResource(R.string.share_more), { open = true }, Modifier.fillMaxWidth())
                DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    MenuLine(R.string.action_copy_link, R.drawable.ic_link) { open = false; actions.onCopyLink() }
                    if (Ready.WATCH_AND_SHARE) MenuLine(R.string.action_share, R.drawable.ic_share) { open = false; actions.onShare() }
                    MenuLine(R.string.action_rename, R.drawable.ic_edit) { open = false; actions.onRename() }
                }
            }
        }
    }
}

@Composable
internal fun MenuLine(text: Int, @DrawableRes icon: Int, danger: Boolean = false, onClick: () -> Unit) {
    val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        { Text(stringResource(text), color = ink, style = MaterialTheme.typography.bodyLarge) },
        onClick,
        leadingIcon = { Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = ink) },
    )
}

/** Its label stops growing at 130 %, like the navigation bar it replaces. */
@Composable
private fun BarButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).heightIn(min = Sizes.navigationBar).padding(vertical = Spacing.small),
        Arrangement.spacedBy(Spacing.inset, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.icon))
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(LargeText.NAV_LABELS_STOP))) {
            Text(text, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
