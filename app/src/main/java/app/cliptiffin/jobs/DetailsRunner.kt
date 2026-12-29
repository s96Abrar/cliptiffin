package app.cliptiffin.jobs

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.db.ClipDao
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.files.Thumbnails
import app.cliptiffin.link.LinkResolver
import app.cliptiffin.link.OEmbedClient
import app.cliptiffin.link.ParsedLink
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Finds the real address, title and picture of clips that have none yet. One clip at a time, the newest first,
 * each at most once per run. TRD section 7.6.
 *
 * [engine] is null only in tests that have none. Then its step is left out, and nothing counts as failed. It only
 * ever gets the canonical address of a clip whose real address is known.
 */
class DetailsRunner(
    private val clips: ClipRepository,
    private val waiting: ClipDao,
    private val resolver: LinkResolver,
    private val oembed: OEmbedClient,
    private val thumbnails: Thumbnails,
    private val moved: MovedClips,
    private val engine: VideoEngine?,
) {
    private val oneAtATime = Mutex()

    /** True when something failed that is worth another try soon. */
    suspend fun run(): Boolean = oneAtATime.withLock {
        val seen = mutableSetOf<Long>()
        var tryAgain = false
        while (true) {
            // Asked again after every clip: one that is saved meanwhile comes first.
            val clip = waiting.waitingForDetails().firstOrNull { it.id !in seen } ?: break
            seen += clip.id
            val attempt = try {
                details(clip, seen)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Attempt.Failed(ErrorCode.UNKNOWN)
            }
            when (attempt) {
                Attempt.Done -> Unit
                is Attempt.Failed -> {
                    clips.applyDetailsError(moved.current(clip.id), attempt.code)
                    if (attempt.code.isWorthAnotherTry) tryAgain = true
                }
                // The engine step has stored its failure already; storing it again would count a try twice.
                is Attempt.Recorded -> if (attempt.worthAnotherTry) tryAgain = true
            }
        }
        tryAgain
    }

    private sealed interface Attempt {
        /** Nothing went wrong. */
        data object Done : Attempt

        /** Something went wrong before the engine; the runner stores it. */
        data class Failed(val code: ErrorCode) : Attempt

        /** The engine step stored the failure on the clip; [worthAnotherTry] says whether to try again soon. */
        data class Recorded(val worthAnotherTry: Boolean) : Attempt
    }

    private suspend fun details(found: ClipEntity, seen: MutableSet<Long>): Attempt {
        var clip = found
        if (clip.needsResolve) {
            val asked = ParsedLink(clip.platform, clip.mediaKey, clip.canonicalUrl, clip.originalUrl, needsResolve = true)
            val link = when (val answer = resolver.resolve(asked)) {
                is Outcome.Err -> return Attempt.Failed(answer.error.code)
                is Outcome.Ok -> answer.value
            }
            val remaining = clips.applyResolved(clip.id, link)
            moved.moved(clip.id, remaining)
            seen += remaining
            clip = waiting.byId(remaining)?.takeIf { it.deletedAt == null } ?: return Attempt.Done
        }
        if (clip.platform == Platform.YOUTUBE && clip.metaState == MetaState.PENDING) {
            val basic = try {
                oembed.details(clip.canonicalUrl)
            } catch (_: IOException) {
                return Attempt.Failed(ErrorCode.OFFLINE)
            }
            if (basic != null) {
                clips.applyBasic(clip.id, basic)
                keepPicture(clip.id, OEmbedClient.pictures(clip.canonicalUrl))
            }
        }
        val video = engine ?: return Attempt.Done
        // Step 3 of TRD §7.6. Its address is the canonical one of a clip whose real address is known.
        val step = EngineDetailsStep(video, clips) { id, address -> keepPicture(id, listOf(address)) }
        if (step.run(clip.id, clip.canonicalUrl)) return Attempt.Done
        return Attempt.Recorded(waiting.byId(clip.id)?.metaError?.isWorthAnotherTry == true)
    }

    /** A clip without a picture is fine; the site's tile stays. */
    private suspend fun keepPicture(clipId: Long, addresses: List<String>) {
        val picture = thumbnails.fetch(clipId, addresses) ?: return
        // Read again: the quick lookup may have stored one a moment ago.
        val before = waiting.byId(clipId)?.thumbPath
        clips.applyThumbnail(clipId, picture.path, picture.width, picture.height, picture.averageColor)
        // The clip may have been deleted meanwhile. Then nothing was changed, and nobody would ever remove the new file.
        val now = waiting.byId(clipId)?.thumbPath
        if (now != picture.path) thumbnails.delete(picture.path)
        if (before != null && before != now) thumbnails.delete(before)
    }
}

/** These keep the clip waiting until the third failure. The same rule as in ClipRepository.applyDetailsError. */
internal val ErrorCode.isWorthAnotherTry: Boolean
    get() = this == ErrorCode.UNKNOWN || retry == RetryPolicy.AUTO || retry == RetryPolicy.UPDATE_ENGINE
