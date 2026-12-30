package app.cliptiffin.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.Samples

/** Every component in every state. ComponentGalleryTest makes the pictures and checks each one. */
class GalleryItem(val name: String, val content: @Composable () -> Unit) {
    override fun toString() = name
}

private fun item(name: String, content: @Composable () -> Unit) = GalleryItem(name) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) { content() }
}

/** Rows bring their own margins. */
private fun rowItem(name: String, content: @Composable () -> Unit) = GalleryItem(name) { Column { content() } }

private const val LONG = "How we rebuilt a 1960s wooden sailing boat in a very small garage, part three of an unexpectedly long series"

private val percent = { _: Long, _: JobType -> 62 }

private fun box(vararg slots: SlotUi) = @Composable {
    // No percentage comes while a download is still being looked up.
    TiffinBox(slots.toList(), { type -> if (slots.any { it.slot.type == type && it.stage == JobStage.FETCHING }) null else 62 }, {}, {})
}

private fun slot(type: JobType, status: SlotStatus, stage: JobStage? = null, error: ErrorCode? = null) =
    SlotUi(Slot(type, status, error = error), Platform.YOUTUBE, quality = VideoQuality.P720, stage = stage)

private fun three(status: SlotStatus, stage: JobStage? = null, error: ErrorCode? = null, change: (SlotUi) -> SlotUi = { it }) =
    box(*JobType.entries.map { change(slot(it, status, stage, error)) }.toTypedArray())

@Composable
private fun ClipRowSample(row: ClipRow, meta: String, selected: Boolean = false) = ClipRowItem(row, meta, {}, {}, {}, progress = percent, selected = selected)

val gallery = listOf(
    item("tiffin-empty") {
        three(SlotStatus.EMPTY)()
        three(SlotStatus.EMPTY) { it.copy(finishSetup = it.slot.type == JobType.TRANSCRIPT, unavailable = it.slot.type != JobType.TRANSCRIPT) }()
    },
    item("tiffin-waiting") { WaitingFor.entries.forEach { why -> three(SlotStatus.QUEUED) { it.copy(waitingFor = why) }() } },
    item("tiffin-working") {
        three(SlotStatus.WORKING, JobStage.FETCHING)()
        three(SlotStatus.WORKING, JobStage.DOWNLOADING)()
        three(SlotStatus.WORKING, JobStage.FINISHING)()
        box(slot(JobType.VIDEO, SlotStatus.STORED), slot(JobType.AUDIO, SlotStatus.EMPTY), slot(JobType.TRANSCRIPT, SlotStatus.WORKING, JobStage.TRANSCRIBING))()
    },
    item("tiffin-stored") { three(SlotStatus.STORED)() },
    item("tiffin-failed") {
        three(SlotStatus.FAILED, error = ErrorCode.STORAGE_FULL)()
        three(SlotStatus.FAILED, error = ErrorCode.RATE_LIMITED) { it.copy(retryAt = "14:30") }()
        three(SlotStatus.FAILED, error = ErrorCode.UNKNOWN)()
    },
    item("pills") {
        MediaPills(JobType.entries.map { Slot(it, SlotStatus.STORED) }, { 62 })
        MediaPills(JobType.entries.map { Slot(it, SlotStatus.WORKING) }, { 62 })
        MediaPills(JobType.entries.map { Slot(it, SlotStatus.WORKING) }, { null })
        MediaPills(JobType.entries.map { Slot(it, SlotStatus.QUEUED) }, { null })
        MediaPills(JobType.entries.map { Slot(it, SlotStatus.FAILED, error = ErrorCode.UNKNOWN) }, { null })
    },
    item("buttons") {
        MainButton("Watch in YouTube", {}, icon = R.drawable.ic_open_in_new)
        MainButton("Play", {}, icon = R.drawable.ic_play_arrow_filled, stored = true)
        MainButton("Save", {}, enabled = false)
        TonalButton("Watch in Facebook", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_open_in_new, large = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkButton("Watched", {}, icon = R.drawable.ic_check)
            TonalButton("Open", {})
            TonalButton("Open", {}, enabled = false)
            PlainButton("Rename", {}, icon = R.drawable.ic_edit)
            PlainButton("Delete clip", {}, danger = true)
            PlainButton("Done", {}, enabled = false)
            SmallTonalButton("Use mobile data", {})
            ClipIconButton(R.drawable.ic_add, "Add a link", {})
        }
        RemoveButton("Remove files from 2 watched clips", "Frees 212 MB", {})
    },
    item("choices") {
        WatchState.entries.forEach { StatusControl(it, {}) }
        RadioRow("720p", true, {}, support = "About 188 MB")
        RadioRow("480p", false, {}, support = "About 96 MB")
    },
    item("filters") {
        ScreenTitle("Library")
        SearchButton("Search titles and text", {})
        FadingRow(contentPadding = PaddingValues(end = 16.dp)) {
            StatusPill("Not watched", true, {}, count = 12, spoken = "Not watched, 12 clips")
            StatusPill("Watching", false, {}, count = 3, spoken = "Watching, 3 clips")
            StatusPill("Watched", false, {})
            StatusPill("All", false, {})
        }
    },
    rowItem("rows") {
        ClipRowSample(Samples.biryani, "Facebook, saved just now")
        ClipRowSample(Samples.ridge, "YouTube, saved yesterday")
        ClipRowSample(Samples.khichuri, "Facebook, saved Friday", selected = true)
        ClipRowSample(Samples.redis, "Opened in another app")
        ClipRowSample(Samples.pending, "Getting the title…")
        ClipRowSample(Samples.redis.copy(id = 90, title = LONG, author = LONG), "Opened in another app")
    },
    item("rows-narrow") {
        // Three pills with their words don't fit here, two do.
        Column(Modifier.width(320.dp), Arrangement.spacedBy(8.dp)) {
            ClipRowSample(Samples.redis, "Opened in another app")
            ClipRowSample(Samples.biryani, "Facebook, saved just now")
        }
    },
    item("continue") {
        // In the app they stand in a list that scrolls sideways, so none is squeezed.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ContinueCard(Samples.redis, "Opened in another app", {}, {})
            ContinueCard(Samples.bike, "Opened in Facebook", {}, {})
        }
    },
    item("question") {
        FinishedCard("Night train through the hills", Samples.train.picture(), {}, {})
        QuestionCard("Tidy up after watching?", "ClipTiffin can remove downloaded video and audio 7 days after you watch them, also from your gallery. Links and text stay.", "Turn on", "Not now", {}, {})
    },
    item("list") {
        GroupHeading("Now")
        ListGroup {
            GroupItem(
                "Three days walking the ridge trail", 0, 3, support = "Video, 62%", oneLine = true, onClick = {},
                leading = { ClipPicture(Samples.ridge.picture(), Modifier.size(56.dp), showLength = false, showDisc = false) },
                endButton = { ClipIconButton(R.drawable.ic_close, "Cancel video", {}) },
                below = { ClipProgress({ 62 }, Modifier.padding(top = 6.dp)) },
            )
            GroupSwitch("Video and audio only on Wi-Fi", true, {}, 1, 3, support = "Text and details always load", leading = { Icon(painterResource(R.drawable.ic_wifi), null) })
            GroupSwitch("Show files in the gallery", false, {}, 2, 3)
        }
        ListGroup { GroupItem("Largest first", 0, 1, onClick = {}) }
    },
    item("messages") {
        Notice("Can’t be downloaded", "Facebook only shows this to people who are signed in. You can still watch it in Facebook.", listOf(NoticeAction("Check again") {}, NoticeAction("Details") {}))
        Notice("Not enough space", "Free up 340 MB more to download this.", emptyList())
        ClipSnackbar("Marked as watched", "Undo", {})
        ClipSnackbar("Your links are safe. Couldn’t get the details.", null, {})
        EmptyState("All caught up") { MainButton("See watched", {}) }
        EmptyState("Nothing saved yet", body = "Save a video from YouTube or Facebook in three taps.")
    },
    item("sheet") {
        SheetHandle()
        SheetBody("Saved", buttons = { TonalButton("Open", {}, Modifier.fillMaxWidth()) }) {
            Text("Sends the title and the YouTube link.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            RadioRow("720p", true, {}, support = "About 188 MB")
        }
    },
)
