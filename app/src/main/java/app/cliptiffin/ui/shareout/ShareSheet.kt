package app.cliptiffin.ui.shareout

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.cliptiffin.R
import app.cliptiffin.core.Ready
import app.cliptiffin.data.ClipView
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareTarget
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.InkButton
import app.cliptiffin.ui.components.RadioRow
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

@Immutable
class ShareActions(
    val onKind: (ShareKind) -> Unit = {},
    /** Null: the phone's own menu. */
    val onSend: (ShareTarget?) -> Unit = {},
    val onCopy: () -> Unit = {},
    val onGet: () -> Unit = {},
)

/** S-11. [icon] gives an app's own picture, this many pixels wide. */
@Composable
fun ShareSheet(state: ShareUiState, actions: ShareActions, icon: suspend (ShareTarget, Int) -> Bitmap?, onClose: () -> Unit) {
    ClipSheet(onClose) { ShareBody(state, actions, icon) }
}

@Composable
internal fun ShareBody(state: ShareUiState, actions: ShareActions, icon: suspend (ShareTarget, Int) -> Bitmap?) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    SheetBody(stringResource(R.string.share_title)) {
        Kinds(state, actions.onKind)
        if (state.missing) {
            InkButton(stringResource(getText(state.kind)), actions.onGet, Modifier.fillMaxWidth().padding(top = Spacing.large), icon = R.drawable.ic_download)
            return@SheetBody
        }
        Text(explain(state), Modifier.padding(top = Spacing.large), color = quiet, style = MaterialTheme.typography.bodyMedium)
        if (state.large) Text(stringResource(R.string.share_large), Modifier.padding(top = Spacing.inset), color = quiet, style = MaterialTheme.typography.bodyMedium)
        val pixels = with(LocalDensity.current) { Sizes.shareCircle.roundToPx() }
        val ways = buildList<@Composable (Modifier) -> Unit> {
            state.targets.forEach { target ->
                add { modifier ->
                    val picture by produceState<Bitmap?>(null, target, pixels) { value = icon(target, pixels) }
                    Way(target.label, { actions.onSend(target) }, modifier) {
                        picture?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.size(Sizes.shareCircle).clip(Corners.full)) }
                    }
                }
            }
            // A file can't be put on the clipboard in a way that other apps understand.
            if (state.kind == ShareKind.LINK || state.kind == ShareKind.TEXT) add { Way(stringResource(R.string.action_copy), actions.onCopy, it) { Sign(R.drawable.ic_content_copy) } }
            add { Way(stringResource(R.string.share_more), { actions.onSend(null) }, it) { Sign(R.drawable.ic_more_horiz) } }
        }
        Columns(ways)
    }
}

/** Equal columns, as many as there is room for, five at most. Larger text needs wider ones. */
@Composable
private fun Columns(ways: List<@Composable (Modifier) -> Unit>) {
    val narrowest = if (LargeText.stacks) Sizes.shareColumnLarge else Sizes.shareColumn * LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = Spacing.large)) {
        val perLine = (maxWidth / narrowest).toInt().coerceIn(1, MOST_COLUMNS)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
            ways.chunked(perLine).forEach { line ->
                Row {
                    line.forEach { way -> way(Modifier.weight(1f)) }
                    repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val MOST_COLUMNS = 5

/** Two by two, or rows when the text is large. */
@Composable
private fun Kinds(state: ShareUiState, onKind: (ShareKind) -> Unit) {
    val kinds = ShareKind.entries.filter { it != ShareKind.TEXT || Ready.TEXT }
    if (LocalDensity.current.fontScale >= LargeText.CHOICES_STACK) {
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            kinds.forEach { RadioRow(kindName(it), it == state.kind, { onKind(it) }, support = below(state.clip, it)) }
        }
        return
    }
    val lines = kinds.chunked(2)
    Column(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(Sizes.tiffinGap)) {
        lines.forEachIndexed { y, line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Sizes.tiffinGap)) {
                line.forEachIndexed { x, kind ->
                    val shape = remember(kinds.size, x, y) {
                        Corners.cell(top = y == 0, bottom = y == lines.lastIndex, start = x == 0, end = x == line.lastIndex)
                    }
                    Cell(kind, below(state.clip, kind), kind == state.kind, if (kind == state.kind) Corners.full else shape, { onKind(kind) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Cell(kind: ShareKind, below: String, selected: Boolean, shape: Shape, onSelect: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.onPrimary else colors.onSurface
    Row(
        modifier.heightIn(min = Sizes.shareKind).clip(shape).background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(horizontal = Spacing.large, vertical = Spacing.small),
        Arrangement.spacedBy(Spacing.item), Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (selected) R.drawable.ic_check else kindIcon(kind)), null, Modifier.size(Sizes.icon), tint = ink)
        Column(Modifier.weight(1f)) {
            Text(kindName(kind), color = ink, style = MaterialTheme.typography.titleSmall)
            Text(below, color = if (selected) ink else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** One way to send it: a circle and its name, one target. */
@Composable
private fun Way(name: String, onClick: () -> Unit, modifier: Modifier, circle: @Composable () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).padding(vertical = Spacing.inset),
        Arrangement.spacedBy(Spacing.inset), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(Sizes.shareCircle), Alignment.Center) { circle() }
        Text(name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Sign(@DrawableRes icon: Int) {
    Box(Modifier.size(Sizes.shareCircle).background(MaterialTheme.colorScheme.surfaceContainerHigh, Corners.full), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.icon))
    }
}

@Composable
private fun explain(state: ShareUiState): String {
    val size = size(state.bytes ?: 0)
    return when (state.kind) {
        ShareKind.LINK -> stringResource(R.string.share_explain_link, siteName(state.clip.row.platform))
        ShareKind.VIDEO -> stringResource(R.string.share_explain_video, size)
        ShareKind.AUDIO -> stringResource(R.string.share_explain_audio, size)
        ShareKind.TEXT -> stringResource(R.string.share_explain_text)
    }
}

/** The second line of a kind: how big it is, or that it isn't here. */
@Composable
private fun below(clip: ClipView, kind: ShareKind): String = when (kind) {
    ShareKind.LINK -> stringResource(R.string.share_link_sub)
    ShareKind.VIDEO -> clip.video?.let { size(it.sizeBytes) } ?: stringResource(R.string.share_not_here)
    ShareKind.AUDIO -> clip.audio?.let { size(it.sizeBytes) } ?: stringResource(R.string.share_not_here)
    ShareKind.TEXT -> stringResource(if (clip.hasTranscript) R.string.share_text_ready else R.string.share_not_here)
}

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun kindName(kind: ShareKind) = stringResource(
    when (kind) {
        ShareKind.LINK -> R.string.kind_link
        ShareKind.VIDEO -> R.string.kind_video
        ShareKind.AUDIO -> R.string.kind_audio
        ShareKind.TEXT -> R.string.kind_text
    },
)

private fun kindIcon(kind: ShareKind) = when (kind) {
    ShareKind.LINK -> R.drawable.ic_link
    ShareKind.VIDEO -> R.drawable.ic_movie
    ShareKind.AUDIO -> R.drawable.ic_graphic_eq
    ShareKind.TEXT -> R.drawable.ic_notes
}

private fun getText(kind: ShareKind) = when (kind) {
    ShareKind.AUDIO -> R.string.share_get_audio
    ShareKind.TEXT -> R.string.share_get_text
    ShareKind.VIDEO, ShareKind.LINK -> R.string.share_get_video
}
