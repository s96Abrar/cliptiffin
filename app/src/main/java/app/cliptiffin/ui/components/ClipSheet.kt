package app.cliptiffin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

/** A sheet over the current screen. Back, a tap outside and a swipe down close it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipSheet(onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        modifier = modifier,
        // Always whole. With a half-open position, which a small sheet has too, the Back after the keyboard's only
        // "collapses" the sheet to where it already is.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = Sizes.maxContent,
        shape = Corners.sheet,
        containerColor = MaterialTheme.clipColors.raised,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.clipColors.scrim,
        dragHandle = { SheetHandle() },
        content = content,
    )
}

@Composable
internal fun SheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 12.dp, bottom = 18.dp)
            .size(Sizes.sheetHandleWidth, Sizes.sheetHandleHeight)
            .background(MaterialTheme.colorScheme.outline, Corners.full),
    )
}

/**
 * What goes into a sheet: a title, content that scrolls when it is too tall, and [buttons] that stay in view
 * above the keyboard. [manyButtons]: in a short window with large text
 * they scroll too.
 */
@Composable
fun SheetBody(
    title: String?,
    modifier: Modifier = Modifier,
    buttons: @Composable (ColumnScope.() -> Unit)? = null,
    manyButtons: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Large text on a phone on its side: three buttons that stay would leave one line for all the rest.
    val together = manyButtons && LargeText.stacks && LocalWindowInfo.current.containerDpSize.height < Sizes.railBelowHeight
    val scroll = Modifier.verticalScroll(rememberScrollState())
    Column(modifier.fillMaxWidth().imePadding().then(if (together) scroll else Modifier).padding(start = Spacing.sheetEdge, end = Spacing.sheetEdge, bottom = Spacing.large)) {
        Column(if (together) Modifier else Modifier.weight(1f, fill = false).then(scroll)) {
            if (title != null) {
                Text(title, Modifier.padding(bottom = Spacing.item).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            content()
        }
        if (buttons != null) {
            Column(
                Modifier.fillMaxWidth().padding(top = Spacing.large),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = buttons,
            )
        }
    }
}
