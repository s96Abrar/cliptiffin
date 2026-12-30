package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MAX_IDS
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.engine.ClipDetails
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.link.LinkParser
import app.cliptiffin.link.ParsedLink
import app.cliptiffin.link.SharedTitle
import app.cliptiffin.link.TitleCleaner
import app.cliptiffin.watch.WatchEvent
import app.cliptiffin.watch.nextWatchState
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

private const val RETRY_DETAILS_AFTER_MS = 3_600_000L

class ClipRepository(
    private val db: ClipTiffinDatabase,
    private val scheduler: DetailsScheduler,
    private val clock: Clock,
) {
    private val clips = db.clips()
    private val media = db.media()
    private val jobs = db.jobs()
    private val transcripts = db.transcripts()

    // Building a thousand rows must not happen on the screen's thread.
    private val background = db.queryExecutor.asCoroutineDispatcher()

    fun library(filter: LibraryFilter): Flow<List<ClipRow>> = db.library().items(
        states = when (filter.tab) {
            LibraryTab.NOT_WATCHED -> listOf(WatchState.NOT_WATCHED)
            LibraryTab.WATCHING -> listOf(WatchState.WATCHING)
            LibraryTab.WATCHED -> listOf(WatchState.WATCHED)
            LibraryTab.ALL -> WatchState.entries
        },
        platform = filter.platform,
        short = filter.underThreeMinutes,
        chosen = filter.stored.isNotEmpty() || filter.nothingStored,
        video = JobType.VIDEO in filter.stored,
        audio = JobType.AUDIO in filter.stored,
        text = JobType.TRANSCRIPT in filter.stored,
        nothing = filter.nothingStored,
        sort = filter.sort.name,
    ).map { items -> items.map { it.toRow() } }.distinctUntilChanged().flowOn(background)

    fun continueRow(): Flow<List<ClipRow>> =
        db.library().continueRow().map { items -> items.map { it.toRow() } }.distinctUntilChanged().flowOn(background)

    fun counts(): Flow<Map<LibraryTab, Int>> = db.library().counts().map { found ->
        val by = found.associate { it.watchState to it.amount }
        mapOf(
            LibraryTab.NOT_WATCHED to (by[WatchState.NOT_WATCHED] ?: 0),
            LibraryTab.WATCHING to (by[WatchState.WATCHING] ?: 0),
            LibraryTab.WATCHED to (by[WatchState.WATCHED] ?: 0),
            LibraryTab.ALL to by.values.sum(),
        )
    }.distinctUntilChanged()

    fun clip(id: Long): Flow<ClipView?> =
        db.library().clip(id).map { it?.toView(readSizes(it.clip.sizesJson)) }.distinctUntilChanged().flowOn(background)

    suspend fun save(sharedText: String, subject: String? = null): SaveResult {
        val link = when (val parsed = LinkParser.parse(sharedText)) {
            is Outcome.Err -> return SaveResult.Rejected(parsed.error.code)
            is Outcome.Ok -> parsed.value
        }
        val words = SharedTitle.from(subject, sharedText)
        val result = db.withTransaction {
            val now = clock.now()
            val known = clips.byKey(link.mediaKey)
            if (known == null) {
                val id = clips.insert(
                    ClipEntity(
                        mediaKey = link.mediaKey, platform = link.platform, canonicalUrl = link.canonicalUrl,
                        originalUrl = link.originalUrl, needsResolve = link.needsResolve, sharedTitle = words, savedAt = now,
                    ),
                )
                clips.insertSearchRow(ClipFtsEntity(id, searchable(words.orEmpty()), "", ""))
                SaveResult.Saved(id)
            } else {
                clips.savedAgain(known.id, now)
                if (known.deletedAt != null) SaveResult.Saved(known.id) else SaveResult.AlreadySaved(known.id, known.watchState)
            }
        }
        scheduler.schedule()
        return result
    }

    suspend fun rename(id: Long, title: String?) {
        val own = title?.let(::oneLine)?.trim().orEmpty()
        val fetchAgain = db.withTransaction {
            val changed = if (own.isEmpty()) clips.forgetOwnTitle(id) else clips.rename(id, own)
            if (changed > 0) writeSearchTitle(id)
            own.isEmpty() && changed > 0
        }
        if (fetchAgain) scheduler.schedule()
    }

    /**
     * The clip now has its real address. When another clip has it already, the two become one: the older stays (the smaller id).
     * TRD §3.3. Returns the id of the clip that remains.
     */
    suspend fun applyResolved(id: Long, link: ParsedLink): Long {
        val remaining = db.withTransaction { resolveOrMerge(id, link) }
        scheduler.schedule()                           // its details can be fetched now
        return remaining
    }

    private suspend fun resolveOrMerge(id: Long, link: ParsedLink): Long {
        val asked = clips.byId(id)
        if (asked == null || asked.deletedAt != null || !asked.needsResolve || link.needsResolve) return id
        val other = clips.byKey(link.mediaKey)
        if (other == null) {
            clips.resolved(id, link.mediaKey, link.canonicalUrl)
            return id
        }
        val keep = if (asked.id < other.id) asked else other
        val drop = if (keep === asked) other else asked
        val trash = mutableListOf<String>()

        // What the kept clip already had, before anything moves (see the jobs below).
        val storedKinds = media.allOfClip(keep.id).filter { it.deletedAt == null }.map { it.kind }.toSet()
        val hasText = transcripts.idOfClip(keep.id) != null
        // Files. A hidden one loses against one that is there.
        val kept = media.allOfClip(keep.id).associateBy { it.kind }
        for (file in media.allOfClip(drop.id)) {
            val mine = kept[file.kind]
            if (mine == null || (mine.deletedAt != null && file.deletedAt == null)) {
                if (mine != null) { trash += mine.uri; media.deleteNow(mine.id) }
                media.moveTo(file.id, keep.id)
            } else {
                trash += file.uri
            }
        }
        // Text
        val text = transcripts.idOfClip(drop.id)
        val moveText = text != null && transcripts.idOfClip(keep.id) == null
        if (moveText) transcripts.moveTo(text, keep.id)
        // Jobs. One that is waiting or running wins over one that has ended, unless the kept clip already had that file or text
        // before the merge. Taken before anything moves, so a file or text moved in here does not count as already had.
        val keptJobs = jobs.allOfClip(keep.id).associateBy { it.type }
        for (job in jobs.allOfClip(drop.id)) {
            val mine = keptJobs[job.type]
            val stored = when (job.type) {
                JobType.VIDEO -> MediaKind.VIDEO in storedKinds
                JobType.AUDIO -> MediaKind.AUDIO in storedKinds
                JobType.TRANSCRIPT -> hasText
            }
            if (mine == null || (job.state.isActive() && !mine.state.isActive() && !stored)) {
                if (mine != null) { mine.outputUri?.let { trash += it }; jobs.deleteNow(mine.id) }
                jobs.moveTo(job.id, keep.id)
            } else {
                job.outputUri?.let { trash += it }
            }
        }
        drop.thumbPath?.let { trash += it }
        trash += "export/${drop.id}"
        db.trash().add(trash.map { TrashEntity(it, clock.now()) })

        val further = if (drop.watchState > keep.watchState) drop else keep
        clips.merged(
            id = keep.id,
            savedAt = maxOf(keep.savedAt, drop.savedAt),
            sharedTitle = keep.sharedTitle ?: drop.sharedTitle,
            title = if (!keep.titleEdited && drop.titleEdited) drop.title else keep.title,
            titleEdited = keep.titleEdited || drop.titleEdited,
            watchState = further.watchState,
            watchedAt = further.watchedAt,
            lastOpenedAt = listOfNotNull(keep.lastOpenedAt, drop.lastOpenedAt).maxOrNull(),
            positionMs = if (keep.positionMs > 0) keep.positionMs else drop.positionMs,
        )
        // The search row can't be moved: its rowid is the clip's id.
        if (moveText) clips.updateSearchBody(keep.id, searchBody(transcripts.texts(keep.id)))
        clips.deleteSearchRow(drop.id)
        clips.deleteNow(drop.id)                       // before the key moves: media_key is unique
        if (keep.needsResolve) clips.resolved(keep.id, link.mediaKey, link.canonicalUrl)
        writeSearchTitle(keep.id)
        return keep.id
    }

    suspend fun applyBasic(id: Long, details: BasicDetails) = db.withTransaction {
        val clip = clips.byId(id) ?: return@withTransaction
        val title = TitleCleaner.clean(clip.platform, details.title, details.author, null)
        if (clips.applyBasic(id, title, details.author?.trim()?.ifEmpty { null }) > 0) writeSearchTitle(id)
    }

    suspend fun applyDetails(id: Long, details: ClipDetails) = db.withTransaction {
        val clip = clips.byId(id) ?: return@withTransaction
        val title = TitleCleaner.clean(clip.platform, details.title, details.author, details.description)
        val sizes = details.sizes.takeIf { it.isNotEmpty() }?.let(::writeSizes)
        val author = details.author?.trim()?.ifEmpty { null }
        if (clips.applyDetails(id, title, author, details.durationMs, sizes, clock.now()) > 0) writeSearchTitle(id)
    }

    suspend fun applyThumbnail(id: Long, path: String, width: Int, height: Int, averageColor: Int) {
        clips.applyThumbnail(id, path, width, height, averageColor)
    }

    suspend fun applyDetailsError(id: Long, code: ErrorCode) {
        val mayRepeat = code == ErrorCode.UNKNOWN || code.retry == RetryPolicy.AUTO || code.retry == RetryPolicy.UPDATE_ENGINE
        clips.applyDetailsError(id, code, mayRepeat, clock.now())
    }

    suspend fun retryDetails(id: Long? = null, atOnce: Boolean = false) {
        val changed = if (id != null) {
            clips.retryDetails(id)
        } else {
            val never = ErrorCode.entries.filter { it.retry == RetryPolicy.NEVER }
            val now = clock.now()
            clips.retryAllDetails(never, if (atOnce) Long.MAX_VALUE else now - RETRY_DETAILS_AFTER_MS, now)
        }
        if (changed > 0) scheduler.schedule()
    }

    suspend fun watch(ids: List<Long>, event: WatchEvent): Map<Long, WatchState> = db.withTransaction {
        val now = clock.now()
        val opened = event == WatchEvent.OPENED_OUTSIDE
        ids.chunked(MAX_IDS).flatMap { part ->
            if (opened) clips.opened(part, now)
            clips.watchStates(part).onEach { clips.setWatchState(it.id, nextWatchState(it.watchState, event), now) }
        }.associate { it.id to it.watchState }
    }

    suspend fun restoreWatch(previous: Map<Long, WatchState>) = db.withTransaction {
        previous.forEach { (id, state) -> clips.setWatchState(id, state, clock.now()) }
    }

    suspend fun lastOpened(id: Long): Long? = clips.lastOpened(id)

    suspend fun restoreLastOpened(id: Long, at: Long?) = clips.setLastOpened(id, at)

    suspend fun delete(ids: List<Long>) = db.withTransaction {
        val now = clock.now()
        ids.chunked(MAX_IDS).forEach { jobs.cancelOfClips(it, now); clips.hide(it, now) }
    }

    /** The files count as used: the daily clean-up must not take what somebody wanted back a moment ago. */
    suspend fun undoDelete(ids: List<Long>) = db.withTransaction {
        ids.chunked(MAX_IDS).forEach { clips.unhide(it); media.touchOfClips(it, clock.now()) }
    }

    /** One limit for every statement, in one transaction: a clip that was saved again meanwhile is not touched. */
    suspend fun purgeDeleted(now: Long, undoMs: Long = UNDO_MS) = db.withTransaction {
        val limit = now - undoMs
        db.trash().addFilesOfPurgedClips(limit, now)
        clips.purgeSearchRows(limit)
        clips.purge(limit)
        Unit
    }

    /** Copies the shown title and the author into the search row. Call it in the transaction that changed them. */
    private suspend fun writeSearchTitle(id: Long) {
        val clip = clips.byId(id) ?: return
        clips.updateSearchTitle(id, searchable((clip.title ?: clip.sharedTitle).orEmpty()), searchable(clip.author.orEmpty()))
    }

    private fun JobState.isActive() = this == JobState.QUEUED || this == JobState.RUNNING
}

internal fun writeSizes(sizes: Map<VideoQuality, Long>): String =
    JsonObject(sizes.entries.associate { it.key.name to JsonPrimitive(it.value) }).toString()

internal fun readSizes(json: String?): Map<VideoQuality, Long> {
    val found = json?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyMap()
    return VideoQuality.entries.mapNotNull { quality ->
        (found[quality.name] as? JsonPrimitive)?.longOrNull?.let { quality to it }
    }.toMap()
}
