package dev.ema.musicprototype.app

import androidx.compose.runtime.mutableStateMapOf

/**
 * Account-scoped observations, not a second copy of the account's liked playlist.
 * A positive VLLM row is stronger evidence than a queue menu's icon. A missing row
 * in a partial/malformed response is never evidence of an unlike.
 * Tickets are allocated BEFORE I/O; late reads cannot undo a completed write or
 * cross a session reset. All access is on the app's main dispatcher.
 */
internal class LikeLedger {
    private data class Observation(val value: Boolean, val ticket: Long)
    private val explicit = mutableStateMapOf<String, Observation>()
    private val members = mutableStateMapOf<String, Long>()
    private val lastWrite = mutableMapOf<String, Long>()
    private var clock = 0L
    private var floor = 0L
    private var completeTicket = 0L
    private var completeIds: Set<String> = emptySet()

    fun beginRead(): Long = ++clock
    fun isCurrent(ticket: Long) = ticket > floor
    private fun accepts(id: String, ticket: Long) =
        isCurrent(ticket) && ticket > (lastWrite[id] ?: floor)
    private fun acceptsPositive(id: String, ticket: Long) =
        accepts(id, ticket) && (ticket >= completeTicket || id in completeIds)

    fun value(id: String): Boolean? = if (id in members) true else explicit[id]?.value

    fun queue(id: String, value: Boolean?, ticket: Long) {
        if (value == null || !accepts(id, ticket) || (value && !acceptsPositive(id, ticket))) return
        if (ticket >= (explicit[id]?.ticket ?: floor)) explicit[id] = Observation(value, ticket)
    }

    fun playlist(ids: Iterable<String>, ticket: Long) {
        for (id in ids) if (acceptsPositive(id, ticket) && ticket >= (members[id] ?: floor)) {
            members[id] = ticket
        }
    }

    /** Called only after all pages of one structurally readable traversal succeeded.
     * Missing previously liked IDs become unknown unless an explicit negative is known.
     * The service can limit/hide rows, so absence is not a blanket negative.
     */
    fun completePlaylist(ids: Set<String>, ticket: Long): Boolean {
        if (!isCurrent(ticket) || ticket < completeTicket) return false
        var changed = completeTicket > floor && completeIds != ids
        completeTicket = ticket
        completeIds = ids.toSet()
        for ((id, observed) in members.toMap()) {
            if (id !in ids && observed <= ticket && accepts(id, ticket)) {
                members.remove(id)
                changed = true
            }
        }
        for ((id, observed) in explicit.toMap()) {
            if (id !in ids && observed.value && observed.ticket <= ticket && accepts(id, ticket)) {
                explicit.remove(id)
                changed = true
            }
        }
        return changed
    }

    fun written(id: String, value: Boolean) {
        val ticket = ++clock
        lastWrite[id] = ticket
        members.remove(id)
        explicit[id] = Observation(value, ticket)
    }

    fun reset() {
        floor = ++clock
        explicit.clear()
        members.clear()
        lastWrite.clear()
        completeTicket = floor
        completeIds = emptySet()
    }
}
