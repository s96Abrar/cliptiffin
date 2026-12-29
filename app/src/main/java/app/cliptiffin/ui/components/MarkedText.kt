package app.cliptiffin.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.clipColors

enum class Mark {
    /** Yellow: words from a text that is on this phone. */
    STORED,
    /** Yellow with an outline: the match that "previous" and "next" move. */
    CURRENT,
    /** A line under a match in a title or a name, which are always here and so never yellow. */
    UNDERLINE,
}

/**
 * A text with marked places. The marks are drawn behind the finished line and only the letters' colour changes, so joined
 * letters stay joined. [places] must begin and end between whole letters: take them from Highlights.
 */
@Composable
fun MarkedText(
    text: String, places: List<IntRange>, mark: Mark, style: TextStyle, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface, maxLines: Int = Int.MAX_VALUE,
) {
    if (places.isEmpty()) {
        Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    val yellow = MaterialTheme.clipColors.stored
    val onYellow = MaterialTheme.clipColors.onStored
    val outline = MaterialTheme.colorScheme.onSurface
    var layout by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }
    val shown = remember(text, places, mark, onYellow) {
        AnnotatedString(text, if (mark == Mark.UNDERLINE) emptyList() else places.map { AnnotatedString.Range(SpanStyle(color = onYellow), it.first, it.last + 1) })
    }
    // Measured again only when the lines break anew, not while the list scrolls.
    val boxes = remember(layout, places) { layout?.let { found -> places.flatMap { found.boxesOf(it) } }.orEmpty() }
    Text(
        shown,
        modifier.drawBehind {
            val corner = CornerRadius(4.dp.toPx())
            val around = 2.dp.toPx()
            for (box in boxes) {
                if (mark == Mark.UNDERLINE) {
                    drawRect(outline, Offset(box.left, box.bottom - around), Size(box.width, around))
                    continue
                }
                val at = Offset(box.left - around, box.top)
                val size = Size(box.width + around * 2, box.height)
                drawRoundRect(yellow, at, size, corner)
                if (mark == Mark.CURRENT) drawRoundRect(outline, at, size, corner, Stroke(around))
            }
        },
        color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, onTextLayout = { layout = it },
    )
}

/** One box for each run of neighbouring letters in a line: a mixed text can have a word in two places of the same line. */
private fun TextLayoutResult.boxesOf(place: IntRange): List<Rect> {
    val result = mutableListOf<Rect>()
    for (index in place) {
        if (index >= layoutInput.text.length) break
        val line = getLineForOffset(index)
        if (line >= lineCount || index >= getLineEnd(line, visibleEnd = true)) continue
        val box = getBoundingBox(index).let { Rect(it.left, getLineTop(line), it.right, getLineBottom(line)) }
        if (box.width <= 0f) continue                                   // a sign or a joiner without a width of its own
        val last = result.lastOrNull()
        if (last != null && last.top == box.top && box.left <= last.right + 1f && box.right >= last.left - 1f) {
            result[result.lastIndex] = Rect(minOf(last.left, box.left), last.top, maxOf(last.right, box.right), last.bottom)
        } else {
            result += box
        }
    }
    return result
}
