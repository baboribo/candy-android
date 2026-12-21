package dev.ema.musicprototype.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LikeLedgerTest {
    @Test fun officialMembershipBeatsMissingOrConflictingQueueIcon() {
        val state = LikeLedger()
        state.playlist(listOf("song"), state.beginRead())
        state.queue("song", null, state.beginRead())
        state.queue("song", false, state.beginRead())
        assertEquals(true, state.value("song"))
        assertNull(state.value("video"))
        assertNull(state.value("notLoadedYet"))
    }

    @Test fun onlyReadableCompleteTraversalCanWithdrawOldMembership() {
        val state = LikeLedger()
        state.playlist(listOf("old", "stillLiked"), state.beginRead())
        state.queue("old", false, state.beginRead())
        val read = state.beginRead()
        state.playlist(listOf("stillLiked"), read)
        assertEquals(true, state.value("old"))
        state.completePlaylist(setOf("stillLiked"), read)
        assertEquals(false, state.value("old"))
        assertEquals(true, state.value("stillLiked"))
        assertNull(state.value("neverSeen"))
    }

    @Test fun absenceWithoutExplicitNegativeIsUnknown() {
        val state = LikeLedger()
        state.queue("old", true, state.beginRead())
        state.completePlaylist(emptySet(), state.beginRead())
        assertNull(state.value("old"))
    }

    @Test fun lateQueueAndContinuationCannotUndoCompletedUnlike() {
        val state = LikeLedger()
        val oldRead = state.beginRead()
        state.playlist(listOf("song"), oldRead)
        state.written("song", false)
        state.playlist(listOf("song"), oldRead)
        state.queue("song", true, oldRead)
        state.completePlaylist(emptySet(), oldRead)
        assertEquals(false, state.value("song"))
        state.playlist(listOf("song"), state.beginRead())
        assertEquals(true, state.value("song"))
    }

    @Test fun laterReadsAndWritesSurviveOlderScanCompletion() {
        val state = LikeLedger()
        val old = state.beginRead()
        state.playlist(listOf("new"), state.beginRead())
        state.written("added", true)
        state.completePlaylist(emptySet(), old)
        assertEquals(true, state.value("new"))
        assertEquals(true, state.value("added"))
    }

    @Test fun anOlderReadCannotResurrectMembershipAfterNewerCompletedScan() {
        val state = LikeLedger()
        val old = state.beginRead()
        state.playlist(listOf("removed"), old)
        state.completePlaylist(emptySet(), state.beginRead())
        state.playlist(listOf("removed"), old)
        state.queue("removed", true, old)
        assertNull(state.value("removed"))
        state.playlist(listOf("removed"), state.beginRead())
        assertEquals(true, state.value("removed"))
    }

    @Test fun resetRejectsOldAccountResponses() {
        val state = LikeLedger()
        val old = state.beginRead()
        state.playlist(listOf("song"), old)
        state.reset()
        state.playlist(listOf("song"), old)
        state.queue("other", true, old)
        assertNull(state.value("song"))
        assertNull(state.value("other"))
        state.queue("song", false, state.beginRead())
        assertEquals(false, state.value("song"))
    }
}
