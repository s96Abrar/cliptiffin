package app.cliptiffin.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Design brief section 5.2.

val ClipShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(28.dp),
    extraExtraLarge = RoundedCornerShape(28.dp),
)

object Corners {
    val full: CornerBasedShape = RoundedCornerShape(percent = 50)
    val lengthChip: CornerBasedShape = RoundedCornerShape(6.dp)
    val sheet: CornerBasedShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val heroBottom: CornerBasedShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

    /** A row of the downloads list and its picture. */
    val row: CornerBasedShape = RoundedCornerShape(12.dp)

    /** Choice and tiffin compartments. */
    val groupOuter: Dp = 24.dp
    val groupInner: Dp = 8.dp

    /** How round the inner corners of a compartment get for a moment when something is stored. */
    val groupInnerPeak: Dp = 20.dp

    /** One piece of a connected row or column: round on the outside, nearly square inside. */
    fun connected(first: Boolean, last: Boolean, vertical: Boolean, outer: Dp = groupOuter, inner: Dp = groupInner): CornerBasedShape =
        RoundedCornerShape(
            topStart = CornerSize(if (first) outer else inner),
            topEnd = CornerSize(if (if (vertical) first else last) outer else inner),
            bottomEnd = CornerSize(if (last) outer else inner),
            bottomStart = CornerSize(if (if (vertical) last else first) outer else inner),
        )

    /** One piece of a connected grid. */
    fun cell(top: Boolean, bottom: Boolean, start: Boolean, end: Boolean): CornerBasedShape = RoundedCornerShape(
        topStart = CornerSize(if (top && start) groupOuter else groupInner),
        topEnd = CornerSize(if (top && end) groupOuter else groupInner),
        bottomEnd = CornerSize(if (bottom && end) groupOuter else groupInner),
        bottomStart = CornerSize(if (bottom && start) groupOuter else groupInner),
    )
}
