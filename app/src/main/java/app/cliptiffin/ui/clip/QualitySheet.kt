package app.cliptiffin.ui.clip

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Settings
import app.cliptiffin.jobs.qualityFor
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.GroupSwitch
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.RadioRow
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.theme.Spacing

/**
 * S-05. [saved] is the quality this site has (null: the first row is chosen). [onGet] gets the choice and whether it is
 * remembered for this site; the caller closes the sheet and starts the video.
 */
@Composable
fun QualitySheet(platform: Platform, sizes: Map<VideoQuality, Long>, saved: VideoQuality?, onGet: (VideoQuality, Boolean) -> Unit, onClose: () -> Unit) {
    ClipSheet(onClose) { QualityBody(platform, sizes, saved, onGet) }
}

@Composable
internal fun QualityBody(platform: Platform, sizes: Map<VideoQuality, Long>, saved: VideoQuality?, onGet: (VideoQuality, Boolean) -> Unit) {
    val rows = qualityRows(platform, sizes)
    // Without a saved choice, the default of Settings (720p, or Better) is chosen; if that row is left out, the first.
    val chosen = saved ?: Settings().qualityFor(platform)
    var selected by remember(platform, rows) { mutableStateOf(if (chosen in rows) chosen else rows.first()) }
    var keep by remember { mutableStateOf(true) }
    val context = LocalContext.current
    SheetBody(stringResource(R.string.quality_title), buttons = {
        MainButton(stringResource(R.string.action_get_video), { onGet(selected, keep) })
    }) {
        rows.forEach { quality ->
            RadioRow(
                text = qualityName(platform, quality),
                selected = quality == selected,
                onSelect = { selected = quality },
                support = sizes[quality]?.let { stringResource(R.string.quality_about, Formatter.formatShortFileSize(context, it)) },
            )
        }
        GroupSwitch(
            title = stringResource(R.string.quality_remember),
            checked = keep,
            onChange = { keep = it },
            index = 0,
            count = 1,
            modifier = Modifier.padding(top = Spacing.large),
            support = stringResource(R.string.quality_remember_body),
            inSheet = true,
        )
    }
}

/** What the site has: the rows it has sizes for, or all of them while no size is known. */
internal fun qualityRows(platform: Platform, sizes: Map<VideoQuality, Long>): List<VideoQuality> {
    val all = when (platform) {
        Platform.YOUTUBE -> listOf(VideoQuality.BEST, VideoQuality.P720, VideoQuality.P480, VideoQuality.DATA_SAVER)
        Platform.FACEBOOK -> listOf(VideoQuality.BEST, VideoQuality.DATA_SAVER)
    }
    return all.filter { sizes.isEmpty() || it in sizes }.ifEmpty { all }
}

@Composable
internal fun qualityName(platform: Platform, quality: VideoQuality): String = stringResource(
    when (platform) {
        Platform.YOUTUBE -> when (quality) {
            VideoQuality.BEST -> R.string.quality_best
            VideoQuality.P720 -> R.string.quality_720
            VideoQuality.P480 -> R.string.quality_480
            VideoQuality.DATA_SAVER -> R.string.quality_saver
        }
        Platform.FACEBOOK -> if (quality == VideoQuality.BEST) R.string.quality_better else R.string.quality_smaller
    },
)
