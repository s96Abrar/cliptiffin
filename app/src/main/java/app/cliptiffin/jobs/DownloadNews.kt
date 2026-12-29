package app.cliptiffin.jobs

import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.components.shortName
import kotlinx.coroutines.flow.StateFlow

/** Tells the owner how a download ended: in the app while it is on the screen, else with a notification. */
class DownloadNews(
    private val messages: Messages,
    private val notifier: QueueNotifier,
    private val isInFront: StateFlow<Boolean>,
    private val text: (Int) -> String,
) {
    fun tell(end: JobEnd) {
        val error = end.error
        when {
            !isInFront.value -> if (error == null) notifier.finished(end.clipId, end.title, end.type, end.thenShare) else notifier.failed(end.clipId, end.title, end.platform, error)
            // The screens show a failure where it happened.
            error != null -> Unit
            else -> {
                val ready = Words.text(readyText(end.type))
                val lower = end.lower?.let { Words(R.string.snack_quality_lower, word = text(it.asked.shortName), word2 = text(it.got.shortName)) }
                messages.show(*listOfNotNull(ready, lower).toTypedArray())
            }
        }
    }

    private fun readyText(type: JobType) = when (type) {
        JobType.VIDEO -> R.string.snack_ready_video
        JobType.AUDIO -> R.string.snack_ready_audio
        JobType.TRANSCRIPT -> R.string.snack_ready_text
    }
}
