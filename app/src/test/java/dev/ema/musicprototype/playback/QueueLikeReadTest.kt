package dev.ema.musicprototype.playback

import dev.ema.musicprototype.app.CatalogChanges
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.MockMusicCatalog
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.testing.failure
import dev.ema.musicprototype.testing.track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueueLikeReadTest {
    private val songs = (0..6).map { track("root$it") }
    private val target = track("target")
    private val first = CatalogContinuation("first")
    private val second = CatalogContinuation("second")

    private fun row(id: String, liked: Boolean?) =
        QueueItem(id, QueueVariant(target, MediaKind.SONG, liked))

    private class Catalog : MusicCatalog by MockMusicCatalog() {
        var root: suspend (QueueSeed) -> QueuePage = { error("unexpected queue") }
        var more: suspend (CatalogContinuation) -> QueuePage = { error("unexpected continuation") }
        var reads = mutableListOf<CatalogContinuation>()
        override suspend fun queue(seed: QueueSeed) = root(seed)
        override suspend fun queuePage(continuation: CatalogContinuation): QueuePage {
            reads += continuation
            return more(continuation)
        }
        override suspend fun apply(edit: LibraryEdit) = setOf(CatalogScope.Library)
    }

    @Test fun oldContinuationAndItsChildrenCannotUndoWritesButTracksStillAppend() = runTest {
        val catalog = Catalog()
        catalog.root = { QueuePage(songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { token ->
            if (token == first) QueuePage(listOf(row("page1", true)), next = second)
            else QueuePage(listOf(row("page2", false)))
        }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        assertTrue(catalog.reads.isEmpty())
        actions.setLiked(target.id, false)
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        assertEquals(false, player.likeState(target.id))
        actions.setLiked(target.id, true)
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        assertEquals(true, player.likeState(target.id))
        assertEquals(listOf(first, second), catalog.reads)
        assertEquals(listOf("page1", "page2"), player.queue.takeLast(2).map { it.id })
        assertEquals(songs.first(), player.currentTrack)
        assertTrue(player.isPlaying)
    }

    @Test fun retriesKeepTheOriginalReadAndNewRootsGetAFreshOne() = runTest {
        val catalog = Catalog()
        catalog.root = { QueuePage(songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { throw failure }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        actions.setLiked(target.id, false)
        runCurrent()
        catalog.more = { QueuePage(listOf(row("retried", true))) }
        player.loadMoreQueue()
        runCurrent()
        assertEquals(false, player.likeState(target.id))
        assertEquals(listOf(first, first), catalog.reads)
        catalog.root = { QueuePage(listOf(row("newRoot", true)), 0) }
        player.startMix(target)
        runCurrent()
        assertEquals(true, player.likeState(target.id))
    }

    @Test fun automixIsANewReadAndItsContinuationInheritsIt() = runTest {
        val catalog = Catalog()
        catalog.root = { seed ->
            if (seed is QueueSeed.Automix) QueuePage(listOf(row("mix", true)), next = second)
            else QueuePage(songs.map { QueueItem.local(it) }, 0, automix = QueueSeed.Automix("RDmix", null))
        }
        catalog.more = { QueuePage(listOf(row("mixMore", true))) }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        actions.setLiked(target.id, false)
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        assertEquals(true, player.likeState(target.id))
        actions.setLiked(target.id, false)
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        assertEquals(false, player.likeState(target.id))
        assertEquals(listOf(second), catalog.reads)
    }

    @Test fun replacingQueueRejectsCancelledTransportThatStillReturns() = runTest {
        val catalog = Catalog()
        val response = CompletableDeferred<QueuePage>()
        catalog.root = { QueuePage(songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { withContext(NonCancellable) { response.await() } }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        player.loadMoreQueue()
        runCurrent()
        catalog.root = { QueuePage(listOf(QueueItem.local(songs.last())), 0) }
        player.startMix(songs.last())
        runCurrent()
        response.complete(QueuePage(listOf(row("cancelled", true)), next = second))
        runCurrent()
        assertNull(player.likeState(target.id))
        assertEquals(listOf(songs.last()), player.queue.map { it.track })
        player.loadMoreQueue()
        runCurrent()
        assertEquals(listOf(first), catalog.reads)
    }

    @Test fun oldContinuationCannotReviveLikeAfterFreshPlaylistRevalidation() = runTest {
        val catalog = Catalog()
        catalog.root = { QueuePage(listOf(row("oldRoot", true)) + songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { QueuePage(listOf(row("oldMore", true))) }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(target)
        runCurrent()
        assertEquals(true, player.likeState(target.id))
        // The fixtures' official liked playlist is fully readable and does not contain target.
        actions.refreshLikedSongs()
        assertNull(player.likeState(target.id))
        player.loadMoreQueue()
        runCurrent()
        assertNull(player.likeState(target.id))
        assertEquals("oldMore", player.queue.last().id)
    }

    @Test fun cancelledOldRootFailureCannotMarkReplacementQueueFailed() = runTest {
        val catalog = Catalog()
        val response = CompletableDeferred<QueuePage>()
        catalog.root = { withContext(NonCancellable) { response.await() } }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(target)
        runCurrent()
        catalog.root = { QueuePage(listOf(QueueItem.local(songs.last())), 0) }
        player.startMix(songs.last())
        runCurrent()
        response.completeExceptionally(failure)
        runCurrent()
        assertEquals(songs.last(), player.currentTrack)
        assertEquals(PlayerModel.QueueStatus.IDLE, player.queueStatus)
    }

    @Test fun restoringSavedQueueDiscardsLiveContinuation() = runTest {
        val catalog = Catalog()
        catalog.root = { QueuePage(songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { QueuePage(listOf(row("old", true))) }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        val saved = player.saved()!!
        player.restore(saved)
        player.loadMoreQueue()
        runCurrent()
        assertTrue(catalog.reads.isEmpty())
        assertEquals(songs, player.queue.map { it.track })
        assertFalse(player.isPlaying)
    }

    @Test fun oldContinuationCannotPublishLikesAfterAccountReset() = runTest {
        val catalog = Catalog()
        catalog.root = { QueuePage(songs.map { QueueItem.local(it) }, 0, next = first) }
        catalog.more = { QueuePage(listOf(row("old", true))) }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope).also { it.mockClock = false }
        player.startMix(songs.first())
        runCurrent()
        actions.resetLikes()
        player.loadMoreQueue()
        runCurrent()
        assertNull(player.likeState(target.id))
        // The like ledger is reset independently of audio; session teardown still owns the queue.
        assertEquals("old", player.queue.last().id)
        player.reset()
        player.loadMoreQueue()
        runCurrent()
        assertEquals(listOf(first), catalog.reads)
    }
}
