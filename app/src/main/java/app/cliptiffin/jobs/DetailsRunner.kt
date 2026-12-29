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
 * [engine] is null until phase 5. Its step is then left out, and nothing counts as failed. It only ever gets the
 * canonical address of a clip whose real address is known.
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
            val error = try {
                details(clip, seen)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ErrorCode.UNKNOWN
            } ?: continue
            clips.applyDetailsError(moved.current(clip.id), error)
            if (error.isWorthAnotherTry) tryAgain = true
        }
        tryAgain
    }

    /** What went wrong, or null. */
    private suspend fun details(found: ClipEntity, seen: MutableSet<Long>): ErrorCode? {
        var clip = found
        if (clip.needsResolve) {
            val asked = ParsedLink(clip.platform, clip.mediaKey, clip.canonicalUrl, clip.originalUrl, needsResolve = true)
            val link = when (val answer = resolver.resolve(asked)) {
                is Outcome.Err -> return answer.error.code
                is Outcome.Ok -> answer.value
            }
            val remaining = clips.applyResolved(clip.id, link)
            moved.moved(clip.id, remaining)
            seen += remaining
            clip = waiting.byId(remaining)?.takeIf { it.deletedAt == null } ?: return null
        }
        if (clip.platform == Platform.YOUTUBE && clip.metaState == MetaState.PENDING) {
            val basic = try {
                oembed.details(clip.canonicalUrl)
            } catch (_: IOException) {
                return ErrorCode.OFFLINE
            }
            if (basic != null) {
                clips.applyBasic(clip.id, basic)
                keepPicture(clip, OEmbedClient.pictures(clip.canonicalUrl))
            }
        }
        if (engine == null) return null
        return when (val answer = engine.details(clip.canonicalUrl)) {
            is Outcome.Err -> answer.error.code
            is Outcome.Ok -> {
                clips.applyDetails(clip.id, answer.value)
                // The first picture stays when this one can't be had.
                answer.value.thumbnailUrl?.let { keepPicture(clip, listOf(it)) }
                null
            }
        }
    }

    /** A clip without a picture is fine; the site's tile stays. */
    private suspend fun keepPicture(clip: ClipEntity, addresses: List<String>) {
        val picture = thumbnails.fetch(clip.id, addresses) ?: return
        // Read again: the quick lookup may have stored one a moment ago.
        val before = waiting.byId(clip.id)?.thumbPath
        clips.applyThumbnail(clip.id, picture.path, picture.width, picture.height, picture.averageColor)
        // The clip may have been deleted meanwhile. Then nothing was changed, and nobody would ever remove the new file.
        val now = waiting.byId(clip.id)?.thumbPath
        if (now != picture.path) thumbnails.delete(picture.path)
        if (before != null && before != now) thumbnails.delete(before)
    }
}

/** These keep the clip waiting until the third failure. The same rule as in ClipRepository.applyDetailsError. */
internal val ErrorCode.isWorthAnotherTry: Boolean
    get() = this == ErrorCode.UNKNOWN || retry == RetryPolicy.AUTO || retry == RetryPolicy.UPDATE_ENGINE
