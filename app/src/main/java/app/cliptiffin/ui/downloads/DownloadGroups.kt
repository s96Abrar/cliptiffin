package app.cliptiffin.ui.downloads

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.NetworkState
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.ui.components.WaitingFor
import java.time.Instant
import java.time.ZoneId

enum class DownloadGroup { NOW, NEXT, NEEDS_YOU, DONE_TODAY }

/** TRD section 7.9, and the only place that decides it. Null: not on this screen. */
fun downloadGroup(item: DownloadItem, now: Long, zone: ZoneId): DownloadGroup? = when (item.state) {
    JobState.RUNNING -> DownloadGroup.NOW
    JobState.QUEUED -> DownloadGroup.NEXT
    JobState.FAILED -> if (waitsForUpdate(item)) DownloadGroup.NEXT else DownloadGroup.NEEDS_YOU
    JobState.DONE -> DownloadGroup.DONE_TODAY.takeIf { dayOf(item.updatedAt, zone) == dayOf(now, zone) }
    JobState.CANCELLED -> null
}

private fun dayOf(time: Long, zone: ZoneId) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

/** It carries on by itself once there is a new engine: "waiting for an update", with "Check now". */
fun waitsForUpdate(item: DownloadItem): Boolean = item.state == JobState.FAILED && item.error?.code == ErrorCode.EXTRACTOR_OUTDATED

/** What a queued job waits for, else null. The clip's compartments use it too. "Use mobile data" belongs to `WIFI`. */
fun waitingFor(item: DownloadItem, network: NetworkState, wifiOnly: Boolean): WaitingFor? = when {
    item.state != JobState.QUEUED -> null
    network == NetworkState.OFFLINE -> WaitingFor.INTERNET
    network == NetworkState.METERED && wifiOnly && item.waitingForWifi -> WaitingFor.WIFI
    else -> WaitingFor.TURN
}
