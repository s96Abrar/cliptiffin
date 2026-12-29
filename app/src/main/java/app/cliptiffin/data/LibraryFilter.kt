package app.cliptiffin.data

import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform

enum class LibraryTab { NOT_WATCHED, WATCHING, WATCHED, ALL }
enum class LibrarySort { NEWEST, OLDEST, SHORTEST }

// stored and nothingStored: a clip that fits any chosen one is shown
data class LibraryFilter(
    val tab: LibraryTab = LibraryTab.NOT_WATCHED, val platform: Platform? = null, val stored: Set<JobType> = emptySet(),
    val nothingStored: Boolean = false, val underThreeMinutes: Boolean = false, val sort: LibrarySort = LibrarySort.NEWEST,
)
