package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import java.text.NumberFormat

/**
 * A short text that changes often, such as a percentage. [text] is read only while drawing, so a change
 * redraws this one text: nothing is composed or measured again. [widest] reserves the room, so nothing jumps.
 * It has no semantics. The parent says it, and less often.
 */
@Composable
internal fun LiveText(text: () -> String, widest: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val room = remember(widest, style, density) { with(density) { measurer.measure(widest, style, maxLines = 1).size.let { it.width.toDp() to it.height.toDp() } } }
    Spacer(
        modifier
            .size(room.first, room.second)
            .drawBehind {
                val line = measurer.measure(text(), style, maxLines = 1, softWrap = false)
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - line.size.width else 0f
                drawText(line, color, Offset(x, (size.height - line.size.height) / 2))
            },
    )
}

/** 62 becomes "62%", written the way the phone's language does it. */
@Composable
internal fun rememberPercentText(): (Int) -> String {
    val locale = LocalLocale.current.platformLocale
    return remember(locale) {
        val format = NumberFormat.getPercentInstance(locale);
        { percent -> format.format(percent / 100.0) }
    }
}
