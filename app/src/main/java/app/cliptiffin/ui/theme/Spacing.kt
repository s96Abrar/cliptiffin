package app.cliptiffin.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** The 4 dp grid from design brief section 5.3. */
object Spacing {
    val screenEdge = 16.dp
    val sheetEdge = 20.dp

    /** Extra inset for a text beside a heading or a group. */
    val inset = 4.dp
    val small = 8.dp
    val item = 12.dp
    val large = 16.dp
    val betweenRows = 20.dp
    val betweenGroups = 20.dp
    val section = 24.dp

    /** Below the last row of a list, before the bottom inset. */
    val listEnd = 24.dp
}

/** Sizes from design brief sections 3, 6.3, 9 and 10. */
object Sizes {
    val touchTarget = 48.dp
    val iconSmall = 16.dp
    val iconPill = 18.dp
    val iconMedium = 20.dp
    /** A LoadingIndicator draws its shape at 38 of 48: at this size the shape is 20 dp. */
    val busyIndicator = 25.dp
    /** Material's switch, so that what stands in its place lines up with it. */
    val switchWidth = 52.dp
    /** What a row of 64 dp has left for its content. */
    val rowContent = 36.dp
    val icon = 24.dp

    val mainButton = 56.dp
    val button = 48.dp
    val smallButton = 40.dp
    val removeButton = 64.dp

    val tiffinTray = 4.dp
    val tiffinGap = 3.dp
    val tiffinCell = 120.dp
    val tiffinCellStacked = 72.dp
    val tiffinEdge = 2.dp
    val pill = 28.dp
    val timePillWidth = 50.dp
    val timePillHeight = 26.dp

    /** S-01: every card's picture is this wide and as high as the card. */
    val cardPicture = 124.dp
    val rowPicture = 120.dp
    val continuePicture = 160.dp
    val continuePictureLargeText = 240.dp
    val listItem = 64.dp
    val listPicture = 56.dp
    val choiceRow = 56.dp
    val choiceGap = 2.dp
    val searchField = 52.dp

    val playDisc = 32.dp
    val shareKind = 68.dp
    val shareCircle = 56.dp
    val shareColumn = 60.dp
    /** With large text a name needs this much to stay whole. */
    val shareColumnLarge = 150.dp
    val pictureInset = 6.dp
    val wavyStroke = 4.dp
    val wavyHeight = 12.dp

    /** S-12: the two tiles and the number circles of the steps. */
    val textTile = 56.dp
    val stepNumber = 32.dp
    /** S-12, Add text: the field is at least this tall. */
    val addTextMin = 160.dp
    /** S-04, the reader: its bar, the fade above its buttons, the picture in its header and one grey line of the loading list. */
    val readerBar = 64.dp
    val readerFade = 40.dp
    val readerPicture = 96.dp
    val readerPictureHeight = 54.dp
    val readerLine = 16.dp
    /** S-08: the picture of a result. */
    val searchPicture = 88.dp
    val searchPictureHeight = 50.dp

    val sheetHandleWidth = 32.dp
    val sheetHandleHeight = 4.dp
    val maxContent = 640.dp
    val gridColumn = 320.dp
    val maxGrid = 1000.dp
    val rail = 80.dp
    val navigationBar = 64.dp
    /** The bar that floats at the bottom is never wider. */
    val floatingBar = 480.dp
    val barBlur = 20.dp
    val barShadow = 16.dp
    val barShadowOffset = DpOffset(0.dp, 4.dp)
    val hairline = 1.dp

    /** Below this height, or from [railFromWidth], the navigation bar becomes a rail. */
    val railBelowHeight = 480.dp
    val railFromWidth = 600.dp
}

/** Text sizes the phone's owner can choose, where a layout changes (design brief section 11). */
object LargeText {
    const val CHOICES_STACK = 1.3f
    const val BOXES_STACK = 1.5f
    const val NAV_LABELS_STOP = 1.3f

    /** From here on boxes and pairs of buttons stack, and nothing is cut to one line. */
    val stacks: Boolean
        @Composable @ReadOnlyComposable get() = LocalDensity.current.fontScale >= BOXES_STACK
}
