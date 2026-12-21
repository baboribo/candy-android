package dev.ema.musicprototype.playback

import dev.ema.musicprototype.app.CatalogChanges
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.MockMusicCatalog
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.SegmentMap
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.testing.FakeCatalog
import dev.ema.musicprototype.testing.track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The queue drives the engine: what plays, what is prepared next, and what the engine reports back. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerEngineTest {
    private val catalog = FakeCatalog()
    private val a = track("a"); private val b = track("b"); private val c = track("c")
    private val blocked = track("x", playable = false)

    /** Records what the model asked for; the test plays the engine's side through [listener]. */
    private class FakeEngine : PlaybackEngine {
        override var listener: PlaybackEngine.Listener? = null
        val loads = mutableListOf<String>()
        var playing: Track? = null
        var prepared: Track? = null
        var startAt = -1.0
        var wantsPlay = false
        var seekedTo: Double? = null
        var repeating = false
        var stopped = false

        var video = false
        var preparedVideo = false
        var shown = false
        var quality: Int? = null

        override fun load(media: PlaybackEngine.Media, next: PlaybackEngine.Media?, startAt: Double, play: Boolean) {
            loads += media.track.id; playing = media.track; video = media.video
            prepared = next?.track; preparedVideo = next?.video == true
            this.startAt = startAt; wantsPlay = play; stopped = false
        }
        override fun setNext(next: PlaybackEngine.Media?) { prepared = next?.track; preparedVideo = next?.video == true }
        override fun setVideoShown(shown: Boolean) { this.shown = shown }
        override fun setVideoQuality(height: Int?) { quality = height }
        override fun setPlaying(playing: Boolean) { wantsPlay = playing }
        override fun seek(seconds: Double) { seekedTo = seconds }
        override fun setRepeat(one: Boolean) { repeating = one }
        override fun stop() { stopped = true; playing = null; prepared = null }

        /** The prepared next track took over at the end of the current one. */
        fun advance() { playing = prepared; prepared = null; listener!!.onAdvanced() }
    }

    private val engine = FakeEngine()

    private fun TestScope.model(catalog: MusicCatalog = this@PlayerEngineTest.catalog, engine: FakeEngine = this@PlayerEngineTest.engine): PlayerModel =
        PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope, engine)

    private fun TestScope.player(vararg tracks: Track): PlayerModel {
        catalog.queueResult = { QueuePage(tracks.map { QueueItem.local(it) }, selectedIndex = 0) }
        return model()
    }

    @Test fun theTappedSongStartsLoadingBeforeTheQueueArrives() = runTest {
        val player = player(a, b, c)
        player.play(a, listOf(a, b, c), QueueSource.Page("list"))
        assertEquals(listOf("a"), engine.loads)
        assertTrue(engine.wantsPlay)
        runCurrent()
        // Same song from the service: no restart, only the next one is prepared.
        assertEquals(listOf("a"), engine.loads)
        assertEquals(b, engine.prepared)
    }

    @Test fun theServiceStartingOnAnotherSongLoadsThatOne() = runTest {
        catalog.queueResult = { QueuePage(listOf(a, b, c).map { QueueItem.local(it) }, selectedIndex = 1) }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope, engine)
        player.play(a, listOf(a, b, c), null)
        runCurrent()
        assertEquals(listOf("a", "b"), engine.loads)
        assertEquals(c, engine.prepared)
        assertEquals(0.0, engine.startAt, 0.0)
    }

    @Test fun queueEditsRefreshPreparedNextWithoutReloadingTheCurrentTrack() = runTest {
        val player = player(a, b, c)
        player.play(a, listOf(a, b, c), QueueSource.Page("list")); runCurrent()
        engine.listener!!.onPosition(12.0)
        val added = track("added")
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(added, PlayerModel.QueuePlacement.NEXT))
        assertEquals(added, engine.prepared)
        val removed = player.removeUpcoming(player.upcoming.first().id)!!
        assertEquals(b, engine.prepared)
        assertTrue(player.undoQueueRemoval(removed))
        assertEquals(added, engine.prepared)
        assertEquals(listOf("a"), engine.loads)
        assertEquals(12.0, player.position, 0.0)
        engine.advance()
        assertEquals(added, player.currentTrack)
        assertEquals(b, engine.prepared)
    }

    @Test fun aGaplessAdvanceMovesTheQueueWithoutReloading() = runTest {
        val player = player(a, blocked, b, c)
        player.play(a, listOf(a, blocked, b, c), null); runCurrent()
        assertEquals(b, engine.prepared)
        engine.listener!!.onPosition(150.0)
        engine.advance()
        assertEquals(b, player.currentTrack)
        assertEquals(0.0, player.position, 0.0)
        assertEquals(listOf("a"), engine.loads)
        assertEquals(c, engine.prepared)
        engine.advance()
        assertEquals(c, player.currentTrack)
        assertNull(engine.prepared)
    }

    @Test fun repeatAllPreparesTheStartOfTheOriginalListAfterStartingInTheMiddle() = runTest {
        // The service's partial watch queue has a blocked row ahead of the tapped song.
        catalog.queueResult = { QueuePage(listOf(blocked, b, c).map { QueueItem.local(it) }, selectedIndex = 1) }
        val player = model()
        player.play(b, listOf(a, blocked, b, c), QueueSource.Page("album"))
        runCurrent()
        player.toggleRepeat()

        assertEquals(b, player.currentTrack)
        assertEquals(c, engine.prepared)
        engine.advance()
        assertEquals(c, player.currentTrack)
        assertEquals(a, engine.prepared)
        engine.advance()
        assertEquals(a, player.currentTrack)
        assertEquals(b, engine.prepared)
        assertEquals(listOf("b"), engine.loads)
        assertFalse(engine.repeating)
    }

    @Test fun manualNextWrapsInRepeatAllAndMovesToAnotherSongInRepeatOne() = runTest {
        catalog.queueResult = { QueuePage(listOf(a, b, c).map { QueueItem.local(it) }, selectedIndex = 2) }
        val player = model()
        player.play(c, listOf(a, b, c), QueueSource.Page("album"))
        runCurrent()
        player.toggleRepeat()

        assertTrue(player.canGoNext)
        assertEquals(a, engine.prepared)
        player.next()
        assertEquals(a, player.currentTrack)

        player.toggleRepeat()
        assertTrue(engine.repeating)
        engine.listener!!.onSkip(next = true)
        assertEquals(b, player.currentTrack)
        assertEquals(b, engine.playing)
        assertTrue(engine.repeating)
        player.toggleRepeat()
        assertFalse(engine.repeating)
    }

    @Test fun startingAnotherListDirectlyResetsRepeatAllAndRepeatOne() = runTest {
        catalog.queueResult = { seed ->
            val list = seed as QueueSeed.FromList
            QueuePage(list.tracks.map { QueueItem.local(it) }, selectedIndex = list.tracks.indexOf(list.start))
        }
        val player = model()
        val album = QueueSource.Page("album")
        val playlist = QueueSource.Page("playlist")
        player.play(a, listOf(a, b), album)
        runCurrent()
        player.toggleRepeat()
        assertEquals(RepeatMode.ALL, player.repeatMode)

        player.play(c, listOf(c, a), playlist)
        assertEquals(RepeatMode.OFF, player.repeatMode)
        runCurrent()
        player.toggleRepeat()
        player.toggleRepeat()
        assertEquals(RepeatMode.ONE, player.repeatMode)
        assertTrue(engine.repeating)

        player.play(b, listOf(a, b), album, shuffle = true)
        assertEquals(RepeatMode.OFF, player.repeatMode)
        assertFalse(engine.repeating)
    }

    @Test fun previousAtTheStartOfRepeatAllRestartsTheFirstSong() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), QueueSource.Page("album"))
        runCurrent()
        player.toggleRepeat()
        assertEquals(RepeatMode.ALL, player.repeatMode)

        engine.listener!!.onPosition(PlayerModel.RESTART_AFTER_SECONDS)
        player.previous()
        assertEquals(a, player.currentTrack)
        assertEquals(0.0, player.position, 0.0)
        assertEquals(0.0, engine.seekedTo!!, 0.0)
        assertEquals(listOf("a"), engine.loads)
        assertEquals(b, engine.prepared)
    }

    @Test fun restoredRepeatAllWaitsForOriginalContinuationBeforePreparingTheWrap() = runTest {
        val token = CatalogContinuation("second original page")
        val originalPage = CompletableDeferred<QueuePage>()
        val catalog = FakeCatalog(object : MusicCatalog by MockMusicCatalog() {
            override suspend fun queuePage(continuation: CatalogContinuation): QueuePage {
                assertEquals(token, continuation)
                return originalPage.await()
            }
        })
        catalog.queueResult = { QueuePage(listOf(a, b).map { QueueItem.local(it) }, selectedIndex = 1, next = token) }
        val player = model(catalog)
        player.play(b, listOf(a, b), QueueSource.Page("playlist"))
        runCurrent()
        player.toggleRepeat()
        assertNull(engine.prepared)

        val saved = QueueStore.decode(Json.parse(QueueStore.encode(player.saved()!!)))!!
        player.reset()
        val restoredEngine = FakeEngine()
        val restored = model(catalog, restoredEngine)
        restored.restore(saved)
        restored.togglePlayPause()
        runCurrent()
        assertNull(restoredEngine.prepared)

        val automix = QueueSeed.Automix("recommended after the playlist", null)
        originalPage.complete(QueuePage(listOf(QueueItem.local(c)), automix = automix))
        runCurrent()
        assertEquals(c, restoredEngine.prepared)
        restoredEngine.advance()
        assertEquals(c, restored.currentTrack)
        assertEquals(a, restoredEngine.prepared)
        restoredEngine.advance()
        assertEquals(a, restored.currentTrack)
        assertEquals(listOf("b"), restoredEngine.loads)
    }

    @Test fun repeatAllReplacesAPreparedRecommendationWithTheFirstOriginalEntry() = runTest {
        val recommended = track("recommended")
        val automix = QueueSeed.Automix("recommended after the playlist", null)
        catalog.queueResult = { seed ->
            if (seed == automix) QueuePage(listOf(QueueItem.local(recommended)), isInfinite = true)
            else QueuePage(listOf(a, b).map { QueueItem.local(it) }, selectedIndex = 1, automix = automix)
        }
        val player = model()
        player.play(b, listOf(a, b), QueueSource.Page("album"))
        runCurrent()
        assertEquals(recommended, engine.prepared)

        player.toggleRepeat()
        assertEquals(a, engine.prepared)
        engine.advance()
        assertEquals(a, player.currentTrack)
        assertEquals(b, engine.prepared)
        player.toggleRepeat()
        player.toggleRepeat()
        player.next()
        assertEquals(recommended, engine.prepared)
    }

    @Test fun anExplicitInfinitePlaylistOnlyCyclesThroughRepeatOne() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), QueueSource.Page("mix"), infinite = true)
        runCurrent()
        player.toggleRepeat()
        assertTrue(engine.repeating)
        player.next()
        assertEquals(b, player.currentTrack)
        assertTrue(engine.repeating)
        assertFalse(player.canGoNext)
        player.toggleRepeat()
        assertFalse(engine.repeating)
    }

    @Test fun aRestoredShuffledRepeatAllKeepsTheSameOrderAcrossEachWrap() = runTest {
        val originals = listOf(a, b, c, track("d"), track("e"))
        val recommended = track("recommended")
        val automix = QueueSeed.Automix("recommended after the playlist", null)
        catalog.queueResult = { seed ->
            if (seed == automix) QueuePage(listOf(QueueItem.local(recommended)), isInfinite = true)
            else QueuePage(originals.map { QueueItem.local(it) }, selectedIndex = 2, automix = automix)
        }
        val player = model()
        player.play(c, originals, QueueSource.Page("playlist"), shuffle = true)
        runCurrent()
        player.toggleRepeat()
        val order = player.queue.map { it.track }.filter { it in originals }
        assertEquals(c, order.first())
        assertEquals(originals.size, order.size)
        assertEquals(originals.toSet(), order.toSet())
        player.jump(player.queue.indexOfFirst { it.track == order.last() }, 42.0)

        val saved = QueueStore.decode(Json.parse(QueueStore.encode(player.saved()!!)))!!
        val restoredEngine = FakeEngine()
        val restored = model(engine = restoredEngine)
        restored.restore(saved)
        assertEquals(order.last(), restored.currentTrack)
        assertEquals(42.0, restored.position, 0.0)
        assertTrue(restored.isShuffling)
        assertFalse(restored.isPlaying)
        assertTrue(restoredEngine.loads.isEmpty())

        restored.togglePlayPause()
        assertEquals(42.0, restoredEngine.startAt, 0.0)
        repeat(2) {
            for (track in order) {
                assertEquals(track, restoredEngine.prepared)
                restoredEngine.advance()
                assertEquals(track, restored.currentTrack)
            }
        }
        assertEquals(listOf(order.last().id), restoredEngine.loads)
    }

    @Test fun skipsFromOutsideTheAppMoveTheQueue() = runTest {
        val player = player(a, b, c)
        player.play(a, listOf(a, b, c), null); runCurrent()
        engine.listener!!.onSkip(next = true)
        assertEquals(b, player.currentTrack)
        assertEquals("b", engine.loads.last())
        assertEquals(c, engine.prepared)
        // Near the start, previous steps back; further in, it restarts the song.
        engine.listener!!.onSkip(next = false)
        assertEquals(a, player.currentTrack)
        engine.listener!!.onPosition(PlayerModel.RESTART_AFTER_SECONDS + 5)
        engine.listener!!.onSkip(next = false)
        assertEquals(a, player.currentTrack)
        assertEquals(0.0, engine.seekedTo!!, 0.0)
    }

    @Test fun shuffleAndMoreQueueChangeWhatIsPreparedNext() = runTest {
        val player = player(a, b, c, track("d"), track("e"), track("f"))
        player.play(a, emptyList(), null); runCurrent()
        assertEquals(b, engine.prepared)
        player.toggleShuffle()
        assertEquals(player.upcoming.first().track, engine.prepared)
        assertEquals(listOf("a"), engine.loads)
    }

    @Test fun theListenersChoicesReachTheEngine() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        player.togglePlayPause()
        assertFalse(engine.wantsPlay)
        player.seek(42.0)
        assertEquals(42.0, engine.seekedTo!!, 0.0)
        player.toggleRepeat()
        assertTrue(engine.repeating)
        // A pause from the headset or notification shows in the app.
        player.togglePlayPause()
        engine.listener!!.onPlayingChanged(false)
        assertFalse(player.isPlaying)
    }

    @Test fun aJumpPlaysAnyPlayableEntryFromTheChosenPoint() = runTest {
        val player = player(a, b, c)
        player.play(a, listOf(a, b, c), null); runCurrent()
        player.jump(2, 30.0)
        assertEquals(c, engine.playing)
        assertEquals(30.0, engine.startAt, 0.0)
        assertTrue(engine.wantsPlay)
        // Back to an earlier song, and within the current one: a seek, no reload.
        player.jump(0, 5.0)
        assertEquals(a, engine.playing)
        player.jump(0, 12.0)
        assertEquals(listOf("a", "c", "a"), engine.loads)
        assertEquals(12.0, engine.seekedTo!!, 0.0)
    }

    @Test fun aJumpToAnEntryThatCantPlayDoesNothing() = runTest {
        val player = player(a, blocked, b)
        player.play(a, listOf(a, blocked, b), null); runCurrent()
        player.jump(1, 10.0)
        assertEquals(0, player.selectedIndex)
        assertEquals(listOf("a"), engine.loads)
    }

    @Test fun aTrackTheServiceWontPlayIsSkipped() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        engine.listener!!.onFailed(PlaybackException.Unplayable("UNPLAYABLE"))
        assertEquals(b, player.currentTrack)
        assertEquals("b", engine.loads.last())
        assertTrue(engine.wantsPlay)
        assertNull(player.failure)
    }

    @Test fun aNetworkFailureIsRetriedOnceFromWhereItStopped() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        engine.listener!!.onPosition(80.0)
        engine.listener!!.onFailed(PlaybackException.Offline())
        assertEquals(listOf("a", "a"), engine.loads)
        assertEquals(80.0, engine.startAt, 0.0)
        assertTrue(engine.wantsPlay)
        assertNull(player.failure)
        // The retry failed too: stop and say why, once.
        engine.listener!!.onFailed(PlaybackException.Offline())
        assertEquals(2, engine.loads.size)
        assertFalse(player.isPlaying)
        assertFalse(engine.wantsPlay)
        assertTrue(player.failure is PlaybackException.Offline)
        player.dismissFailure()
        assertNull(player.failure)
        // The next track gets its own retry.
        player.next()
        engine.listener!!.onFailed(PlaybackException.Offline())
        assertEquals(listOf("a", "a", "b", "b"), engine.loads)
    }

    @Test fun aSignedOutSessionStopsAtOnce() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        engine.listener!!.onFailed(PlaybackException.SignedOut())
        assertEquals(listOf("a"), engine.loads)
        assertEquals(a, player.currentTrack)
        assertFalse(player.isPlaying)
        assertTrue(player.failure is PlaybackException.SignedOut)
    }

    @Test fun anOutdatedSolverStopsAtOnce() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        engine.listener!!.onFailed(PlaybackException.SolverOutdated("c271e571"))
        assertEquals(listOf("a"), engine.loads)
        assertFalse(player.isPlaying)
        assertTrue(player.failure is PlaybackException.SolverOutdated)
    }

    @Test fun theLastTrackFailingStops() = runTest {
        val player = player(a)
        player.play(a, listOf(a), null); runCurrent()
        engine.listener!!.onFailed(PlaybackException.Unplayable("UNPLAYABLE"))
        assertFalse(player.isPlaying)
        assertTrue(player.failure is PlaybackException.Unplayable)
    }

    @Test fun theEndOfTheQueueStopsAndPlayingAgainStartsOver() = runTest {
        val player = player(a)
        player.play(a, listOf(a), null); runCurrent()
        engine.listener!!.onEnded()
        assertFalse(player.isPlaying)
        assertEquals(a.duration!!, player.position, 0.0)
        player.togglePlayPause()
        assertTrue(engine.wantsPlay)
        assertEquals(0.0, player.position, 0.0)
    }

    @Test fun theMockClockStaysOffWithAnEngine() = runTest {
        val player = player(a, b).also { it.mockClock = true }
        player.play(a, listOf(a, b), null); runCurrent()
        advanceTimeBy(5_000); runCurrent()
        assertEquals(0.0, player.position, 0.0)
    }

    @Test fun aListingWithoutLengthsTakesTheAudiosLength() = runTest {
        // An artist's top songs list play counts, not lengths; that list is the queue as shown.
        val untimed = track("u", duration = null)
        val player = player(untimed, b)
        player.play(untimed, listOf(untimed, b), null); runCurrent()
        assertEquals(0.0, player.duration, 0.0)
        engine.listener!!.onDuration("u", 253.3)
        engine.listener!!.onPosition(120.0)
        assertEquals(253.3, player.duration, 0.0)
        assertEquals(120.0, player.position, 0.0)
        assertEquals(120.0 / 253.3, player.progress.toDouble(), 1e-6)
        // The listing's own length wins when it has one.
        engine.listener!!.onDuration("b", 999.0)
        player.next()
        assertEquals(b.duration!!, player.duration, 0.0)
    }

    @Test fun aRestoredQueueWaitsPausedAndLoadsWhenPlayed() = runTest {
        val player = player(a, b)
        player.restore(SavedQueue(listOf(a, b).map { QueueItem.local(it) }, index = 0, position = 95.0, prefersVideo = false, source = null))
        assertEquals(a, player.currentTrack)
        assertEquals(95.0, player.position, 0.0)
        assertFalse(player.isPlaying)
        assertTrue(engine.loads.isEmpty())
        player.togglePlayPause()
        assertEquals(listOf("a"), engine.loads)
        assertEquals(95.0, engine.startAt, 0.0)
        assertTrue(engine.wantsPlay)
        assertEquals(b, engine.prepared)
    }

    @Test fun theSystemsResumeLoadsTheRestoredQueuePaused() = runTest {
        val player = player(a, b)
        player.restore(SavedQueue(listOf(a, b).map { QueueItem.local(it) }, 1, 10.0, false, null))
        player.prepareToResume()
        assertEquals(listOf("b"), engine.loads)
        assertFalse(engine.wantsPlay)
        // Already loaded: nothing more to do.
        player.prepareToResume()
        assertEquals(1, engine.loads.size)
    }

    @Test fun whatIsSavedIsWhatShows() = runTest {
        val player = player(a, b)
        assertNull(player.saved())
        player.play(a, listOf(a, b), QueueSource.Page("list")); runCurrent()
        engine.listener!!.onPosition(30.0)
        val saved = player.saved()!!
        assertEquals(listOf("a", "b"), saved.items.map { it.track.id })
        assertEquals(0, saved.index)
        assertEquals(30.0, saved.position, 0.0)
        assertEquals(QueueSource.Page("list"), saved.source)
    }

    private val song = track("song"); private val clip = track("clip", duration = 230.0)
    private val paired = QueueItem("set1", QueueVariant(song, MediaKind.SONG), QueueVariant(clip, MediaKind.OFFICIAL_VIDEO),
        SegmentMap(listOf(SegmentMap.Segment(0.0, 20.0, 200.0))))
    private val videoOnly = QueueItem("set2", QueueVariant(track("uv"), MediaKind.USER_VIDEO))

    @Test fun choosingVideoPlaysTheVideoWithItsPictureAtTheMatchingPosition() = runTest {
        catalog.queueResult = { QueuePage(listOf(paired, videoOnly), selectedIndex = 0) }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope, engine)
        player.play(song, listOf(song), null); runCurrent()
        assertFalse(engine.video)
        // A video-only entry has no song to play: it is a video even in 노래 mode.
        assertTrue(engine.preparedVideo)
        engine.listener!!.onPosition(30.0)
        player.showVideo(true)
        assertTrue(player.playsVideo)
        assertEquals("clip", engine.loads.last())
        assertTrue(engine.video)
        assertEquals(50.0, engine.startAt, 0.0)
        assertTrue(engine.preparedVideo)
    }

    @Test fun aVideoOnlyEntryPlaysWithItsPictureInSongMode() = runTest {
        catalog.queueResult = { QueuePage(listOf(videoOnly), selectedIndex = 0) }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope, engine)
        player.play(videoOnly.track, listOf(videoOnly.track), null); runCurrent()
        assertFalse(player.prefersVideo)
        assertTrue(player.playsVideo)
        assertTrue(engine.video)
    }

    @Test fun thePictureIsFetchedOnlyWhileASurfaceShowsIt() = runTest {
        val player = player(a)
        player.videoShown(true)
        player.videoShown(true)
        player.videoShown(false)
        assertTrue(engine.shown)
        player.videoShown(false)
        assertFalse(engine.shown)
    }

    @Test fun theChosenQualityAndTheOffersReachBothSides() = runTest {
        val player = player(a)
        engine.listener!!.onVideoQualities(listOf(2160, 1080, 720), playing = 1080)
        assertEquals(listOf(2160, 1080, 720), player.videoQualities)
        assertEquals(1080, player.videoHeight)
        player.setVideoQuality(2160)
        assertEquals(2160, engine.quality)
        assertEquals(2160, player.chosenVideoHeight)
        player.setVideoQuality(null)
        assertNull(engine.quality)
    }

    @Test fun signOutStopsTheEngine() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        player.reset()
        assertTrue(engine.stopped)
    }
}
