package app.cliptiffin.jobs

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.engine.VideoEngine

/**
 * The last step of [DetailsWorker] for one clip (TRD §7.6): title, author, length, sizes and picture from the engine.
 * Call it only for a resolved clip, with its canonical address. [savePicture] keeps the old picture when it fails.
 */
class EngineDetailsStep(
    private val engine: VideoEngine,
    private val clips: ClipRepository,
    private val savePicture: suspend (clipId: Long, address: String) -> Unit,
) {
    /** False when it failed. The clip then holds the reason already. */
    suspend fun run(clipId: Long, canonicalUrl: String): Boolean {
        val details = when (val answer = engine.details(canonicalUrl)) {
            is Outcome.Ok -> answer.value
            is Outcome.Err -> {
                clips.applyDetailsError(clipId, answer.error.code)
                return false
            }
        }
        clips.applyDetails(clipId, details)
        details.thumbnailUrl?.let { savePicture(clipId, it) }
        // A live video keeps its title and picture, and is asked for again later: its length and sizes come at its end.
        if (details.isLive) clips.applyDetailsError(clipId, ErrorCode.LIVE_NOT_SUPPORTED)
        return !details.isLive
    }
}
