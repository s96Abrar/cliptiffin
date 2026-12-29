package app.cliptiffin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.ClipProgress
import app.cliptiffin.ui.components.ClipRowItem
import app.cliptiffin.ui.components.ContinueCard
import app.cliptiffin.ui.components.FadingRow
import app.cliptiffin.ui.components.FinishedCard
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.ListGroup
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.RadioRow
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.SearchButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.SlotUi
import app.cliptiffin.ui.components.SmallTonalButton
import app.cliptiffin.ui.components.StatusControl
import app.cliptiffin.ui.components.StatusPill
import app.cliptiffin.ui.components.TiffinBox
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.portrait
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Spacing

// The building blocks put together the way the mockups do it, for looking at. The real screens come in later phases.

private val meta = mapOf(1L to "Facebook, saved just now", 2L to "YouTube, saved yesterday", 3L to "Facebook, saved Friday", 4L to "Stopped at 7:58", 5L to "Facebook, saved Monday", 7L to "Opened in YouTube")

@Composable
fun SampleLibrary(padding: PaddingValues, watching: Boolean = false) {
    LazyColumn(contentPadding = padding) {
        item {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(stringResource(R.string.lib_title), Modifier.weight(1f))
                ClipIconButton(R.drawable.ic_add, stringResource(R.string.a11y_add), {})
            }
        }
        item { SearchButton(stringResource(R.string.lib_search_hint), {}, Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp)) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FadingRow(Modifier.weight(1f), PaddingValues(start = 16.dp)) {
                    StatusPill(stringResource(R.string.status_not_watched), !watching, {}, count = 12)
                    StatusPill(stringResource(R.string.status_watching), watching, {}, count = 3)
                    StatusPill(stringResource(R.string.status_watched), false, {})
                    StatusPill(stringResource(R.string.lib_tab_all), false, {})
                }
                ClipIconButton(R.drawable.ic_filter_list, stringResource(R.string.a11y_filter), {})
            }
        }
        if (watching) {
            item { FinishedCard("Night train through the hills", Samples.train.picture(), {}, {}, Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
        } else {
            item { Text(stringResource(R.string.lib_continue), Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall) }
            item {
                LazyRow(Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(listOf(Samples.redis to "Stopped at 7:58", Samples.bike to "Opened in Facebook", Samples.wheel to "Stopped at 2:10")) { (row, line) -> ContinueCard(row, line, {}, {}) }
                }
            }
        }
        items(if (watching) listOf(Samples.train, Samples.redis, Samples.bike) else listOf(Samples.biryani, Samples.ridge, Samples.khichuri), key = { it.id }) {
            ClipRowItem(it, meta.getValue(it.id), {}, {}, {}, progress = { _, _ -> 62 })
        }
    }
}

@Composable
fun SampleClip(row: ClipRow, state: WatchState, slots: List<SlotUi>, progress: (JobType) -> Int? = { null }) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ClipPicture(row.picture(), Modifier.fillMaxWidth().height(if (row.portrait) 375.dp else 232.dp), Corners.heroBottom, landscapeFrame = true, showDisc = false)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
            Text(row.title.orEmpty(), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            val quiet = MaterialTheme.colorScheme.onSurfaceVariant
            Text(row.author.orEmpty(), Modifier.padding(top = 4.dp), color = quiet, style = MaterialTheme.typography.bodyMedium)
            Text("${siteName(row.platform)}, saved yesterday", color = quiet, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(20.dp))
            val watch = stringResource(R.string.action_watch_in, siteName(row.platform))
            if (row.positionMs > 0) {
                MainButton(stringResource(R.string.action_resume, "7:58"), {}, icon = R.drawable.ic_play_arrow_filled, stored = true)
                TonalButton(watch, {}, Modifier.padding(top = 8.dp).fillMaxWidth(), icon = R.drawable.ic_open_in_new)
            } else {
                MainButton(watch, {}, icon = R.drawable.ic_open_in_new)
            }
            val anything = slots.any { it.slot.status != SlotStatus.EMPTY }
            Text(
                stringResource(if (anything) R.string.clip_on_phone else R.string.clip_put_here),
                Modifier.padding(top = 24.dp, bottom = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            TiffinBox(slots, progress, {}, {})
            Spacer(Modifier.height(24.dp))
            StatusControl(state, {})
        }
    }
}

fun workingSlots() = Samples.slots(SlotStatus.WORKING, SlotStatus.QUEUED, SlotStatus.STORED)
    .map { SlotUi(it, Platform.FACEBOOK, stage = JobStage.DOWNLOADING) }

fun storedSlots() = Samples.slots(SlotStatus.STORED, SlotStatus.EMPTY, SlotStatus.STORED)
    .map { SlotUi(it, Platform.YOUTUBE, quality = VideoQuality.P720) }

@Composable
fun SampleDownloads(padding: PaddingValues) {
    LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = padding) {
        item { ScreenTitle(stringResource(R.string.nav_downloads), Modifier.padding(start = 4.dp, top = 12.dp)) }
        item {
            GroupHeading(stringResource(R.string.dl_now))
            ListGroup { DownloadRow(Samples.ridge, "Video, 62%", 0, 1) { ClipProgress({ 62 }, Modifier.padding(top = 6.dp)) } }
        }
        item {
            GroupHeading(stringResource(R.string.dl_next))
            ListGroup {
                DownloadRow(Samples.wheel, "Video, waiting for Wi-Fi", 0, 2) { SmallTonalButton(stringResource(R.string.action_use_mobile_data), {}, Modifier.padding(top = 6.dp)) }
                DownloadRow(Samples.biryani, "Audio, waiting its turn", 1, 2)
            }
        }
    }
}

@Composable
private fun DownloadRow(row: ClipRow, line: String, index: Int, count: Int, below: (@Composable () -> Unit)? = null) {
    GroupItem(
        row.title.orEmpty(), index, count, support = line, oneLine = true, onClick = {},
        leading = { ClipPicture(row.picture(), Modifier.size(56.dp), showLength = false, showDisc = false, showPlayed = false) },
        endButton = { ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_cancel_job, stringResource(R.string.kind_video)), {}) },
        below = below?.let { { it() } },
    )
}

@Composable
fun SampleShareSheet() {
    SheetBody(stringResource(R.string.save_done), buttons = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlainButton(stringResource(R.string.action_rename), {}, Modifier.offset(x = (-16).dp), icon = R.drawable.ic_edit)
            Spacer(Modifier.weight(1f))
            PlainButton(stringResource(R.string.action_done), {})
            TonalButton(stringResource(R.string.action_open), {})
        }
    }) {
        Text("Sends the title and the YouTube link.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        RadioRow("720p", true, {}, support = "About 188 MB")
        RadioRow("480p", false, {}, support = "About 96 MB")
    }
}
