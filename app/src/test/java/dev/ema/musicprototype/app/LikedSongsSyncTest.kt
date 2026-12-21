package dev.ema.musicprototype.app

import dev.ema.musicprototype.data.network.NetworkValidation
import dev.ema.musicprototype.data.network.Validation
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.MockMusicCatalog
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.Playlist
import dev.ema.musicprototype.domain.PlaylistDetail
import dev.ema.musicprototype.domain.PlaylistKind
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.playback.SavedQueue
import dev.ema.musicprototype.testing.FakeCatalog
import dev.ema.musicprototype.testing.failure
import dev.ema.musicprototype.testing.track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LikedSongsSyncTest {
    private val token = CatalogContinuation("next")
    private class Pages : MusicCatalog by MockMusicCatalog() {
        override val likedSongsPageId = "VLLM"
        var first = listOf(track("first"))
        var second = listOf(track("second"))
        var next: CatalogContinuation? = CatalogContinuation("next")
        var pageFails = false
        var readable = true
        var requests = 0
        override suspend fun playlist(id: String): PlaylistDetail {
            requests++
            val playlist = Playlist(id, "likes", PlaylistKind.AUTOMATIC, "", null, Artwork.Midnight, first.map { it.id })
            return PlaylistDetail(playlist, first, next = next, membershipReadable = readable)
        }
        override suspend fun playlistPage(continuation: CatalogContinuation): PlaylistDetail.Page {
            requests++
            if (pageFails) throw failure
            return PlaylistDetail.Page(second, null, readable)
        }
    }

    @Test fun firstAndContinuationRowsBecomeLikedWithoutPlayback() = runTest {
        val catalog = Pages()
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope)
        val read = actions.loadPlaylist("VLLM")
        assertTrue(player.isFavorite("first"))
        assertNull(player.likeState("second"))
        actions.loadPlaylistPage("VLLM", token, read.likeTicket)
        assertTrue(player.isFavorite("second"))
        assertNull(player.likeState("notPresent"))
        assertEquals(2, catalog.requests)
    }

    @Test fun partialRefreshFailureAndMalformedTerminalPreserveOldMembership() = runTest {
        val catalog = Pages()
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        actions.refreshLikedSongs()
        catalog.second = emptyList()
        catalog.pageFails = true
        actions.refreshLikedSongs()
        assertEquals(true, actions.confirmedLiked("second"))
        catalog.pageFails = false
        catalog.readable = false
        actions.refreshLikedSongs()
        assertEquals(true, actions.confirmedLiked("second"))
        catalog.readable = true
        actions.refreshLikedSongs()
        assertNull(actions.confirmedLiked("second"))
    }

    @Test fun successfulWriteIsReconciledAndOldContinuationCannotUndoUnlike() = runTest {
        val pages = Pages()
        val catalog = FakeCatalog(pages)
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val read = actions.loadPlaylist("VLLM")
        actions.setLiked("second", false)
        runCurrent()
        assertEquals(false, actions.confirmedLiked("second"))
        actions.loadPlaylistPage("VLLM", token, read.likeTicket)
        assertEquals(false, actions.confirmedLiked("second"))
        actions.refreshLikedSongs()
        assertEquals(true, actions.confirmedLiked("second"))
    }

    @Test fun restoredQueueAndSuccessfulWritesAreSavedButFailedWriteRollsBack() = runTest {
        val catalog = FakeCatalog()
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val player = PlayerModel(catalog, actions, backgroundScope)
        val item = QueueItem("entry", QueueVariant(track("song"), MediaKind.SONG, true),
            QueueVariant(track("video"), MediaKind.OFFICIAL_VIDEO, false))
        player.restore(SavedQueue(listOf(item), 0, 0.0, false, null))
        assertTrue(player.isCurrentTrackFavorite)
        assertEquals(false, player.likeState("video"))
        player.toggleFavorite()
        assertFalse(player.isCurrentTrackFavorite)
        assertEquals(true, player.saved()!!.items[0].primary.isLiked)
        runCurrent()
        assertEquals(listOf(LibraryEdit.Like("song", false)), catalog.applied)
        assertEquals(false, player.saved()!!.items[0].primary.isLiked)
        catalog.applyResult = { throw failure }
        player.toggleFavorite()
        runCurrent()
        assertFalse(player.isCurrentTrackFavorite)
        assertEquals(false, player.saved()!!.items[0].primary.isLiked)
        player.reset()
        assertNull(player.likeState("song"))
    }

    @Test fun sessionResetCancelsInFlightWriteAndRejectsOldQueueRead() = runTest {
        val response = CompletableDeferred<Set<CatalogScope>>()
        val catalog = object : MusicCatalog by MockMusicCatalog() {
            override suspend fun apply(edit: LibraryEdit): Set<CatalogScope> = response.await()
        }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val old = actions.beginLikeRead()
        actions.setLiked("old", true)
        runCurrent()
        assertEquals(true, actions.value(LibraryActions.Key.Like("old"), null))
        actions.resetLikes()
        response.complete(setOf(CatalogScope.Library))
        runCurrent()
        actions.observeQueueLikes(listOf(QueueItem("entry", QueueVariant(track("old"), MediaKind.SONG, true))), old)
        assertNull(actions.value(LibraryActions.Key.Like("old"), null))
        assertFalse(actions.isWriting(LibraryActions.Key.Like("old")))
    }

    @Test fun equalFreshFirstPageGetsNewContinuationTicket() = runTest {
        val catalog = Pages()
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val first = actions.loadPlaylist("VLLM")
        val next = actions.loadPlaylist("VLLM")
        assertEquals(first.detail, next.detail)
        assertNotEquals(first.likeTicket, next.likeTicket)
        actions.loadPlaylistPage("VLLM", token, first.likeTicket)
        assertEquals(true, actions.confirmedLiked("second"))
    }

    @Test fun externalLaterPageRemovalInvalidatesCachedLikedList() = runTest {
        val catalog = Pages()
        val changes = CatalogChanges()
        val actions = LibraryActions(catalog, changes, backgroundScope)
        actions.refreshLikedSongs()
        assertEquals(0, changes.revision(CatalogScope.PlaylistScope("VLLM")))
        catalog.second = emptyList()
        actions.refreshLikedSongs()
        assertEquals(1, changes.revision(CatalogScope.PlaylistScope("VLLM")))
        assertNull(actions.confirmedLiked("second"))
    }

    @Test fun reconnectRestartsFailedTraversalAtFirstPage() = runTest {
        val catalog = Pages().apply { pageFails = true }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        backgroundScope.launch { actions.watchLikedSongs(network) }
        runCurrent()
        assertEquals(true, actions.confirmedLiked("first"))
        advanceTimeBy(151)
        runCurrent()
        assertEquals(2, catalog.requests)
        assertNull(actions.confirmedLiked("second"))
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        catalog.pageFails = false
        advanceTimeBy(LIKED_REFRESH_RETRY_MS * 2)
        runCurrent()
        assertEquals(2, catalog.requests)
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        advanceTimeBy(151)
        runCurrent()
        assertEquals(4, catalog.requests)
        assertEquals(true, actions.confirmedLiked("second"))
    }

    @Test fun retryAndLaterConnectivityEventsCannotCrossSessionReset() = runTest {
        val catalog = Pages().apply { pageFails = true }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        val old = backgroundScope.launch { actions.watchLikedSongs(network) }
        runCurrent()
        advanceTimeBy(151)
        runCurrent()
        assertEquals(2, catalog.requests)
        actions.resetLikes()
        catalog.pageFails = false
        advanceTimeBy(LIKED_REFRESH_RETRY_MS * 2)
        runCurrent()
        assertEquals(2, catalog.requests)
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        assertEquals(2, catalog.requests)
        assertNull(actions.confirmedLiked("first"))
        old.cancel()
        runCurrent()
        backgroundScope.launch { actions.watchLikedSongs(network) }
        runCurrent()
        advanceTimeBy(151)
        runCurrent()
        assertEquals(4, catalog.requests)
        assertEquals(true, actions.confirmedLiked("second"))
    }

    @Test fun cancelledForegroundReadCannotPublishEvenIfTransportReturns() = runTest {
        val response = CompletableDeferred<PlaylistDetail>()
        val pages = Pages()
        val catalog = object : MusicCatalog by pages {
            override suspend fun playlist(id: String): PlaylistDetail =
                withContext(NonCancellable) { response.await() }
        }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        backgroundScope.launch { actions.watchLikedSongs(network) }
        runCurrent()
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        response.complete(pages.playlist("VLLM"))
        runCurrent()
        assertNull(actions.confirmedLiked("first"))
        assertNull(actions.confirmedLiked("second"))
    }

    @Test fun refreshDistinguishesTransportFailureFromInvalidResponse() = runTest {
        val catalog = Pages().apply { pageFails = true }
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        assertEquals(LikedRefreshResult.RETRYABLE, actions.refreshLikedSongs())
        catalog.pageFails = false
        catalog.readable = false
        assertEquals(LikedRefreshResult.STOPPED, actions.refreshLikedSongs())
        catalog.readable = true
        assertEquals(LikedRefreshResult.COMPLETE, actions.refreshLikedSongs())
    }

    @Test fun ordinaryPlaylistIsNotLikedMembership() = runTest {
        val catalog = Pages()
        val actions = LibraryActions(catalog, CatalogChanges(), backgroundScope)
        val read = actions.loadPlaylist("other")
        actions.loadPlaylistPage("other", token, read.likeTicket)
        assertNull(actions.confirmedLiked("first"))
        assertNull(actions.confirmedLiked("second"))
    }
}
