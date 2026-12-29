package app.cliptiffin.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A share link can turn out to be a clip that is saved already; the two then become one (TRD section 3.3).
 * A screen that shows the one that went follows it here. Only for screens that are open now, so it is not stored.
 */
class MovedClips {
    private val moved = MutableStateFlow(emptyMap<Long, Long>())

    fun moved(from: Long, to: Long) {
        if (from != to) moved.update { it + (from to to) }
    }

    fun current(id: Long): Long = follow(moved.value, id)

    fun follow(id: Long): Flow<Long> = moved.map { follow(it, id) }.distinctUntilChanged()

    // A clip only ever moves to a smaller number, so this ends.
    private tailrec fun follow(all: Map<Long, Long>, id: Long): Long {
        val next = all[id] ?: return id
        return if (next < id) follow(all, next) else next
    }
}
