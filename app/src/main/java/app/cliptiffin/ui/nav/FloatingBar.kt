package app.cliptiffin.ui.nav

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

/** What scrolls behind a floating bar, kept as a drawing so that the bar can show it blurred. */
@Stable
internal class BehindBar(val drawing: GraphicsLayer) {
    var place by mutableStateOf(Offset.Zero)
}

@Composable
internal fun rememberBehindBar(): BehindBar {
    val drawing = rememberGraphicsLayer()
    return remember(drawing) { BehindBar(drawing) }
}

/** Android 12 can blur, but only from 12L on does a blurred copy follow what moves in the original. */
internal val canBlurBehind: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2

/** On the content that runs behind the bar. */
@Composable
internal fun Modifier.behindBar(behind: BehindBar): Modifier {
    if (!canBlurBehind) return this
    return onGloballyPositioned { behind.place = it.positionInWindow() }
        .drawWithContent {
            behind.drawing.record { this@drawWithContent.drawContent() }
            drawLayer(behind.drawing)
        }
        // Inside the drawing: between two rows there is the page, not nothing.
        .background(MaterialTheme.colorScheme.background)
}

/** A round bar that floats over the page: the page shows through it, blurred. Where Android can't blur, hardly at all. */
@Composable
internal fun FloatingBar(behind: BehindBar, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val page = MaterialTheme.colorScheme.background
    Box(
        modifier
            .fillMaxWidth()
            // Below the bar the page fades away: no words behind the phone's own buttons, and no slice of a row
            // that a finger or a screen reader could still reach.
            .background(Brush.verticalGradient(0.3f to page.copy(alpha = 0f), 1f to page))
            // A group counts as covering what lies behind it; without buttons to choose from it says nothing itself.
            .selectableGroup()
            .pointerInput(Unit) {}
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = Spacing.screenEdge, top = Spacing.small, end = Spacing.screenEdge, bottom = Spacing.small),
        Alignment.Center,
    ) {
        Box(Modifier.widthIn(max = Sizes.floatingBar)) {
            Box(Modifier.matchParentSize().onlyOutside().dropShadow(Corners.full, Shadow(Sizes.barShadow, MaterialTheme.clipColors.barShadow, offset = Sizes.barShadowOffset)))
            Box(
                Modifier
                    .clip(Corners.full)
                    .frosted(behind)
                    .border(Sizes.hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), Corners.full),
            ) { content() }
        }
    }
}

/** A shadow under a see-through bar would darken it. */
private fun Modifier.onlyOutside() = drawWithCache {
    val bar = Path().apply { addOutline(Corners.full.createOutline(size, layoutDirection, this@drawWithCache)) }
    onDrawWithContent { clipPath(bar, ClipOp.Difference) { this@onDrawWithContent.drawContent() } }
}

@Composable
private fun Modifier.frosted(behind: BehindBar): Modifier {
    val clip = MaterialTheme.clipColors
    if (!canBlurBehind) return background(clip.barSolid)
    var place by remember { mutableStateOf(Offset.Zero) }
    val blurred = rememberGraphicsLayer()
    return onGloballyPositioned { place = it.positionInWindow() }
        .drawWithContent {
            val radius = Sizes.barBlur.toPx()
            blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            blurred.record { translate(behind.place.x - place.x, behind.place.y - place.y) { drawLayer(behind.drawing) } }
            drawLayer(blurred)
            drawRect(clip.bar)
            drawContent()
        }
}
