package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors

/** The wave of a running download. [progress] is read only while drawing. Without a percentage it runs back and forth. */
@Composable
fun ClipProgress(progress: () -> Int?, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(progress)
    val known by remember { derivedStateOf { current() != null } }
    val calm = LocalReducedMotion.current
    val stroke = with(LocalDensity.current) { Stroke(Sizes.wavyStroke.toPx(), cap = StrokeCap.Round) }
    val color = MaterialTheme.clipColors.workingEdge
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    // The status line beside it says the percentage.
    val size = modifier.fillMaxWidth().height(Sizes.wavyHeight).clearAndSetSemantics {}
    if (known || calm) {
        LinearWavyProgressIndicator(
            progress = { (current() ?: 0) / 100f },
            modifier = size,
            color = color,
            trackColor = track,
            stroke = stroke,
            trackStroke = stroke,
            amplitude = if (calm) ({ 0f }) else WavyProgressIndicatorDefaults.indicatorAmplitude,
        )
    } else {
        LinearWavyProgressIndicator(modifier = size, color = color, trackColor = track, stroke = stroke, trackStroke = stroke)
    }
}
