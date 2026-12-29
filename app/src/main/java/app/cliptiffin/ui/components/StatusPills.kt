package app.cliptiffin.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes

/** A sideways scrolling row that fades out before whatever is pinned at its end. */
@Composable
fun FadingRow(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (!scroll.canScrollForward) return@drawWithContent
                val fade = FadeWidth.toPx()
                val rtl = layoutDirection == LayoutDirection.Rtl
                val left = if (rtl) 0f else size.width - fade
                val shades = listOf(Color.Black, Color.Transparent)
                drawRect(
                    Brush.horizontalGradient(if (rtl) shades.reversed() else shades, startX = left, endX = left + fade),
                    Offset(left, 0f),
                    Size(fade, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            .selectableGroup()
            .horizontalScroll(scroll)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

private val FadeWidth = 28.dp

/** Chooses which clips are shown. 40 dp to look at, 48 dp to touch. [spoken] says the count as a sentence. */
@Composable
fun StatusPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, count: Int? = null, spoken: String = text) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerHigh, MaterialTheme.motionScheme.fastEffectsSpec())
    val content by animateColorAsState(if (selected) colors.onPrimary else colors.onSurface, MaterialTheme.motionScheme.fastEffectsSpec())
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) view.bringIntoView() }
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .bringIntoViewRequester(view)
            .selectable(selected, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = spoken }
            .heightIn(min = Sizes.touchTarget),
        Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(Corners.full)
                .background(container)
                .indication(source, ripple())
                .heightIn(min = Sizes.smallButton)
                .padding(horizontal = 16.dp)
                .clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = content, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            if (count != null) Text(count.toString(), color = content.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
    }
}
