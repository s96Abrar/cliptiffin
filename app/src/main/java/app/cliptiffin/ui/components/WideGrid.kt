package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** The rows share the screen in columns: a wide window, and text of a size that leaves room for it. */
@Composable
internal fun rowsSideBySide(): Boolean = LocalWindowInfo.current.containerDpSize.width >= Sizes.railFromWidth && !LargeText.stacks

internal fun rowColumns(sideBySide: Boolean): GridCells = if (sideBySide) GridCells.Adaptive(Sizes.gridColumn) else GridCells.Fixed(1)

/** One column stays easy to read at [Sizes.maxContent]; that width has no room for two. */
internal fun Modifier.rowsWidth(sideBySide: Boolean): Modifier = widthIn(max = if (sideBySide) Sizes.maxGrid else Sizes.maxContent).fillMaxSize()

/** Between two rows of a column they touch almost, as in every group; cards side by side need more. */
internal fun rowGap(sideBySide: Boolean): Dp = if (sideBySide) Spacing.small else Sizes.choiceGap

/** For titles and headings. */
internal val FullLine: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
