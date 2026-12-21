package dev.ema.musicprototype.playback

import dev.ema.musicprototype.app.CatalogChanges
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.Artist
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.testing.FakeCatalog
import dev.ema.musicprototype.testing.failure
import dev.ema.musicprototype.testing.track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerModelTest {
    private val catalog = FakeCatalog()
    private val a = track("a"); private val b = track("b"); private val c = track("c")
    private val blocked = track("x", playable = false)

    /** A player whose queue is exactly [tracks], as the service would send it. */
    private fun TestScope.player(vararg tracks: Track, clock: Boolean = false): PlayerModel {
        catalog.queueResult = { QueuePage(tracks.map { QueueItem.local(it) }, selectedIndex = 0) }
        return PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope).also { it.mockClock = clock }
    }

    @Test fun sleepAfterCurrentSongStopsBeforeNextAndOverridesRepeatForOneBoundary() = runTest {
        val short=track("short",duration=2.0)
        val player=player(short,b,clock=true)
        player.play(short,listOf(short,b),QueueSource.Page("sleep"));runCurrent()
        player.toggleRepeat()
        if(player.repeatMode!=RepeatMode.ONE) player.toggleRepeat()
        assertEquals(RepeatMode.ONE,player.repeatMode)
        assertTrue(player.sleepAfterTrack())
        advanceTimeBy(2_001);runCurrent()
        assertFalse(player.isPlaying)
        assertEquals(short,player.currentTrack)
        assertEquals(2.0,player.position,0.0)
        assertEquals(SleepTimerState.Off,player.sleepTimer.state)
        assertEquals(RepeatMode.ONE,player.repeatMode)
        player.togglePlayPause()
        assertTrue(player.isPlaying)
        assertEquals(0.0,player.position,0.0)
        player.togglePlayPause()
    }

    @Test fun manualSkipCancelsOnlyTrackEndAndAccountResetCancelsEverything() = runTest {
        val player=player(a,b,c)
        assertFalse(player.sleepAfterTrack())
        player.play(a,listOf(a,b,c),null);runCurrent()
        assertTrue(player.sleepAfterTrack())
        player.seek(1.0)
        assertEquals(SleepTimerState.TrackEnd,player.sleepTimer.state)
        player.next()
        assertEquals(b,player.currentTrack)
        assertEquals(SleepTimerState.Off,player.sleepTimer.state)
        assertTrue(player.startSleepTimer(15,false))
        player.next()
        assertEquals(c,player.currentTrack)
        assertTrue(player.sleepTimer.state is SleepTimerState.Timed)
        player.reset()
        assertEquals(SleepTimerState.Off,player.sleepTimer.state)
    }

    @Test fun aShortTimelineEstimateCannotRewindTheNativeSleepBoundary() {
        assertEquals(2880L, playbackDurationMs(998L, 2880L, true))
        assertEquals(2900L, playbackDurationMs(2900L, 2880L, true))
        assertEquals(2880L, playbackDurationMs(Long.MIN_VALUE, 2880L, true))
        assertEquals(998L, playbackDurationMs(998L, 2880L, false))
        assertNull(playbackDurationMs(Long.MIN_VALUE, 2880L, false))
    }

    @Test fun nativeSleepBoundaryDisarmsAndDoesNotAdvanceTheQueue() = runTest {
        val engine=SleepTestEngine()
        catalog.queueResult={QueuePage(listOf(a,b).map{QueueItem.local(it)},selectedIndex=0)}
        val player=PlayerModel(catalog,LibraryActions(catalog,CatalogChanges(),backgroundScope),backgroundScope,
            engine,sleepNow={testScheduler.currentTime})
        player.play(a,listOf(a,b),QueueSource.Page("sleep"));runCurrent()
        assertTrue(player.sleepAfterTrack())
        assertTrue(engine.pauseAtEnd)
        engine.listener!!.onPlayingChanged(false)
        engine.listener!!.onSleepBoundary()
        engine.listener!!.onEnded()
        assertFalse(player.isPlaying)
        assertEquals(a,player.currentTrack)
        assertEquals(SleepTimerState.Off,player.sleepTimer.state)
        assertFalse(engine.pauseAtEnd)
        player.togglePlayPause()
        assertTrue(player.isPlaying)
        assertEquals(0.0,engine.lastSeek ?: -1.0,0.0)
    }

    @Test fun alreadyQueuedAdvanceRestoresTheSleepingTrackAndKeepsNextPlayable() = runTest {
        val engine = SleepTestEngine()
        catalog.queueResult = { QueuePage(listOf(a, b).map { QueueItem.local(it) }, selectedIndex = 0) }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope),
            backgroundScope, engine, sleepNow = { testScheduler.currentTime })
        player.play(a, listOf(a, b), QueueSource.Page("sleep"))
        runCurrent()
        assertTrue(player.sleepAfterTrack())
        engine.listener!!.onAdvanced()
        assertFalse(player.isPlaying)
        assertEquals(a, player.currentTrack)
        assertEquals(Triple(a.id, player.duration, false), engine.lastLoad)
        assertEquals(SleepTimerState.Off, player.sleepTimer.state)
        assertFalse(engine.pauseAtEnd)
        player.togglePlayPause()
        assertEquals(0.0, player.position, 0.0)
        engine.listener!!.onAdvanced()
        assertEquals(b, player.currentTrack)
    }

    private class SleepTestEngine: PlaybackEngine {
        override var listener: PlaybackEngine.Listener?=null
        var pauseAtEnd=false
        var lastSeek: Double?=null
        var lastLoad: Triple<String, Double, Boolean>? = null
        override fun load(media: PlaybackEngine.Media,next: PlaybackEngine.Media?,startAt: Double,play: Boolean) {
            lastLoad = Triple(media.track.id, startAt, play)
        }
        override fun setNext(next: PlaybackEngine.Media?) {}
        override fun setPlaying(playing: Boolean) {}
        override fun seek(seconds: Double) { lastSeek=seconds }
        override fun setRepeat(one: Boolean) {}
        override fun stop() {}
        override fun setVideoShown(shown: Boolean) {}
        override fun setVideoQuality(height: Int?) {}
        override fun setPauseAtTrackEnd(enabled: Boolean) { pauseAtEnd=enabled }
    }

    @Test fun theTappedSongShowsBeforeTheServiceQueueArrives() = runTest {
        val answer = CompletableDeferred<QueuePage>()
        catalog.queueResult = { answer.await() }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope).also { it.mockClock = false }
        player.play(b, listOf(a, b, c), QueueSource.Page("list"))
        runCurrent()
        assertEquals(b, player.currentTrack)
        assertTrue(player.isPlaying)
        assertEquals(PlayerModel.QueueStatus.LOADING, player.queueStatus)
        player.seek(42.0)
        // The service's queue keeps the position when it starts on the same song.
        answer.complete(QueuePage(listOf(a, b, c).map { QueueItem.local(it) }, selectedIndex = 1))
        runCurrent()
        assertEquals(3, player.queue.size)
        assertEquals(b, player.currentTrack)
        assertEquals(42.0, player.position, 0.0)
        assertEquals(listOf("local.c"), player.upcoming.map { it.id })
    }

    @Test fun aFailedQueueCanBeRetried() = runTest {
        val player = player(a, b)
        catalog.queueResult = { throw failure }
        player.play(a, listOf(a, b), null)
        runCurrent()
        assertEquals(PlayerModel.QueueStatus.FAILED, player.queueStatus)
        catalog.queueResult = { QueuePage(listOf(a, b).map { QueueItem.local(it) }, 0) }
        player.retryQueue()
        runCurrent()
        assertEquals(PlayerModel.QueueStatus.IDLE, player.queueStatus)
        assertEquals(2, player.queue.size)
    }

    @Test fun nextSkipsEntriesThatCantPlay() = runTest {
        val player = player(a, blocked, c)
        player.play(a, listOf(a, blocked, c), null); runCurrent()
        assertTrue(player.canGoNext)
        player.next()
        assertEquals(c, player.currentTrack)
        assertFalse(player.canGoNext)
        player.next()
        assertEquals(c, player.currentTrack)
    }

    @Test fun previousRestartsASongUnderwayAndStepsBackNearItsStart() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), null); runCurrent()
        player.next()
        player.seek(PlayerModel.RESTART_AFTER_SECONDS + 1)
        player.previous()
        assertEquals(b, player.currentTrack)
        assertEquals(0.0, player.position, 0.0)
        player.previous()
        assertEquals(a, player.currentTrack)
    }

    @Test fun theMockClockMovesOnAtTheEndAndStopsAfterTheLastSong() = runTest {
        val short = track("s", duration = 3.0); val last = track("l", duration = 2.0)
        val player = player(short, last, clock = true)
        player.play(short, listOf(short, last), null); runCurrent()
        advanceTimeBy(2_001)
        assertEquals(2.0, player.position, 0.0)
        advanceTimeBy(1_000)
        assertEquals(last, player.currentTrack)
        advanceTimeBy(3_000)
        assertEquals(last, player.currentTrack)
        assertFalse(player.isPlaying)
        // Playing again after the end starts the last song over.
        player.togglePlayPause()
        assertEquals(0.0, player.position, 0.0)
        assertTrue(player.isPlaying)
        player.togglePlayPause()
    }

    @Test fun repeatStartsTheSongOver() = runTest {
        val short = track("s", duration = 2.0)
        val player = player(short, b, clock = true)
        player.play(short, listOf(short, b), null); runCurrent()
        player.toggleRepeat()
        advanceTimeBy(2_001)
        assertEquals(short, player.currentTrack)
        assertEquals(0.0, player.position, 0.0)
        player.togglePlayPause()
    }

    @Test fun shuffleKeepsTheCurrentSongAndTurningItOffRestoresTheOrder() = runTest {
        val tracks = (1..20).map { track("t$it") }
        val player = player(*tracks.toTypedArray())
        player.play(tracks[0], tracks, null); runCurrent()
        player.toggleShuffle()
        assertEquals(tracks[0], player.currentTrack)
        assertEquals(tracks.drop(1).toSet(), player.upcoming.map { it.track }.toSet())
        player.toggleShuffle()
        assertEquals(tracks.drop(1), player.upcoming.map { it.track })
    }

    @Test fun startingWithNothingToShowClearsTheOldSong() = runTest {
        val player = player(a)
        player.play(a, listOf(a), null); runCurrent()
        catalog.queueResult = { CompletableDeferred<QueuePage>().await() }
        player.startRadio(Artist("ar", "Artist", Artwork.Midnight, description = null), emptyList(), "RDEM1")
        assertEquals(null, player.currentTrack)
        assertFalse(player.isPlaying)
    }

    @Test fun mediaSwitchRequiresAnOppositeKind() = runTest {
        val player = player(a)
        val song = QueueVariant(a, MediaKind.SONG)
        val video = QueueVariant(b, MediaKind.OFFICIAL_VIDEO)
        fun restore(primary: QueueVariant, counterpart: QueueVariant?) {
            player.restore(SavedQueue(listOf(QueueItem("entry", primary, counterpart)), 0, 0.0, false, null))
        }
        restore(song, null)
        assertFalse(player.canSwitchMedia)
        restore(video, null)
        assertFalse(player.canSwitchMedia)
        assertTrue(player.isShowingVideo)
        restore(song, QueueVariant(b, MediaKind.SONG))
        assertFalse(player.canSwitchMedia)
        restore(song, video)
        assertTrue(player.canSwitchMedia)
        player.showVideo(true)
        assertTrue(player.isShowingVideo)
    }

    @Test fun upcomingSectionsPreserveOrderAndOnlyUseAKnownFiniteBoundary() = runTest {
        val player = player(a, b, c)
        val items = listOf(a, b, c).map { QueueItem.local(it) }
        val saved = SavedQueue(items, 0, 0.0, false, QueueSource.Page("list"), repeatScopeSize = 2)
        player.restore(saved)
        assertEquals(listOf(items[1]), player.upcomingSections.next)
        assertEquals(listOf(items[2]), player.upcomingSections.recommended)
        assertEquals(player.upcoming, player.upcomingSections.next + player.upcomingSections.recommended)
        player.toggleRepeat()
        assertEquals(RepeatMode.ALL, player.repeatMode)
        assertEquals(listOf(items[1]), player.upcomingSections.next)
        assertTrue(player.upcomingSections.recommended.isEmpty())
        player.restore(saved.copy(index = 1))
        assertTrue(player.upcomingSections.next.isEmpty())
        assertEquals(listOf(items[2]), player.upcomingSections.recommended)
        player.restore(saved.copy(source = QueueSource.Radio("mix"), repeatScopeSize = null))
        assertEquals(player.upcoming, player.upcomingSections.next)
        assertTrue(player.upcomingSections.recommended.isEmpty())
    }

    @Test fun duplicateRequiresOneMoreIdenticalAddAndCreatesIndependentEntries() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), QueueSource.Page("list")); runCurrent()
        val placement = PlayerModel.QueuePlacement.NEXT
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(b, placement))
        assertEquals(2, player.queue.size)
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(b, placement))
        assertEquals(listOf(b, b), player.upcoming.map { it.track })
        assertEquals(2, player.upcoming.map { it.id }.toSet().size)
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(b, placement))
        assertEquals(a, player.currentTrack)
        assertEquals(0.0, player.position, 0.0)
    }

    @Test fun duplicateConfirmationDoesNotSurvivePlaybackAdvanceOrRepeatChange() = runTest {
        val player = player(a, b, c)
        player.play(a, listOf(a, b, c), QueueSource.Page("list")); runCurrent()
        val placement = PlayerModel.QueuePlacement.NEXT
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(c, placement))
        player.next()
        assertEquals(b, player.currentTrack)
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(c, placement))
        player.toggleRepeat()
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(c, placement))
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(c, placement))
        assertEquals(listOf(c, c), player.upcoming.map { it.track })
    }

    @Test fun manualAddUsesExactServiceMediaAndNeverInstallsTheLookupQueue() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), QueueSource.Page("list")); runCurrent()
        val video = track("video")
        val pairedSong = track("song")
        val paired = QueueItem("remote.paired", QueueVariant(video, MediaKind.OFFICIAL_VIDEO),
            QueueVariant(pairedSong, MediaKind.SONG),
            dev.ema.musicprototype.domain.SegmentMap(listOf(dev.ema.musicprototype.domain.SegmentMap.Segment(12.0, 0.0, 100.0))))
        catalog.resolveResult = { paired }
        val original = player.currentItem!!.id
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(video, PlayerModel.QueuePlacement.NEXT))
        val entry = player.upcoming.first()
        assertEquals(paired.primary, entry.primary)
        assertEquals(paired.counterpart, entry.counterpart)
        assertEquals(paired.segmentMap, entry.segmentMap)
        assertTrue(entry.manuallyAdded)
        assertEquals(original, player.currentItem!!.id)
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(pairedSong, PlayerModel.QueuePlacement.NEXT))
        catalog.resolveResult = { QueueItem.local(c) }
        assertEquals(PlayerModel.QueueAddResult.METADATA_UNAVAILABLE, player.addToQueue(track("missing"), PlayerModel.QueuePlacement.END))
        assertEquals(listOf(entry, QueueItem.local(b)), player.upcoming)
        catalog.resolveResult = { throw failure }
        assertEquals(PlayerModel.QueueAddResult.METADATA_UNAVAILABLE, player.addToQueue(track("offline"), PlayerModel.QueuePlacement.END))
        assertEquals(original, player.currentItem!!.id)
    }

    @Test fun aLateManualLookupCannotEditAReplacementQueue() = runTest {
        val player = player(a, b)
        player.play(a, listOf(a, b), QueueSource.Page("first")); runCurrent()
        val answer = CompletableDeferred<QueueItem?>()
        catalog.resolveResult = { answer.await() }
        var result: PlayerModel.QueueAddResult? = null
        val job = backgroundScope.launch { result = player.addToQueue(c, PlayerModel.QueuePlacement.END) }
        runCurrent()
        assertFalse(player.canAddToQueue)
        player.play(a, listOf(a, b), QueueSource.Page("replacement")); runCurrent()
        // A confirmation belongs to the new queue, not the old pending read.
        assertEquals(PlayerModel.QueueAddResult.DUPLICATE, player.addToQueue(b, PlayerModel.QueuePlacement.NEXT))
        answer.complete(QueueItem.local(c))
        runCurrent()
        job.join()
        assertEquals(PlayerModel.QueueAddResult.UNAVAILABLE, result)
        assertEquals(listOf(b), player.upcoming.map { it.track })
        assertTrue(player.canAddToQueue)
        catalog.resolveResult = { QueueItem.local(b) }
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(b, PlayerModel.QueuePlacement.NEXT))
        assertEquals(listOf(b, b), player.upcoming.map { it.track })
    }

    @Test fun laterOriginalPagesExtendLoadedEndWithoutReorderingManualEntries() = runTest {
        val player = player(a, b)
        val more = CatalogContinuation("original-page")
        val answer = CompletableDeferred<QueuePage>()
        val appended = track("manual")
        catalog.queueResult = { QueuePage(listOf(a, b).map { QueueItem.local(it) }, selectedIndex = 0, next = more) }
        catalog.queuePageResult = { answer.await() }
        player.play(a, listOf(a, b), QueueSource.Page("paged")); runCurrent()
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(appended, PlayerModel.QueuePlacement.END))
        assertEquals(listOf(b, appended), player.upcoming.map { it.track })
        answer.complete(QueuePage(listOf(QueueItem.local(c))))
        runCurrent()
        assertEquals(listOf(b, appended, c), player.upcoming.map { it.track })
        assertEquals(4, player.saved()!!.repeatScopeSize)
        player.restore(QueueStore.decode(dev.ema.musicprototype.data.innertube.Json.parse(QueueStore.encode(player.saved()!!)))!!)
        assertEquals(listOf(b, appended, c), player.upcoming.map { it.track })
    }

    @Test fun manualEndPrecedesRecommendationsAndEditsAreLocalAndRestorable() = runTest {
        val player = player(a, b, c)
        val items = listOf(a, b, c).map { QueueItem.local(it) }
        player.restore(SavedQueue(items, 0, 24.0, false, QueueSource.Page("list"), repeatScopeSize = 2))
        val added = track("new")
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(added, PlayerModel.QueuePlacement.END))
        assertEquals(listOf(b, added, c), player.upcoming.map { it.track })
        val entry = player.upcoming[1]
        assertTrue(entry.manuallyAdded)
        assertTrue(player.moveUpcoming(entry.id, items[1].id))
        assertFalse(player.moveUpcoming(entry.id, items[2].id))
        assertEquals(listOf(added, b, c), player.upcoming.map { it.track })
        val removed = player.removeUpcoming(items[2].id)!!
        assertTrue(player.upcomingSections.recommended.isEmpty())
        assertTrue(player.undoQueueRemoval(removed))
        assertEquals(listOf(c), player.upcomingSections.recommended.map { it.track })
        assertEquals(24.0, player.position, 0.0)
        val saved = player.saved()!!
        assertEquals(3, saved.repeatScopeSize)
        player.restore(QueueStore.decode(dev.ema.musicprototype.data.innertube.Json.parse(QueueStore.encode(saved)))!!)
        assertEquals(listOf(added, b), player.upcomingSections.next.map { it.track })
        assertTrue(player.upcoming[0].manuallyAdded)
    }

    @Test fun addingWhilePlayingRecommendationDoesNotPromotePlayedRecommendationsIntoRepeatAll() = runTest {
        val player = player(a, b, c)
        val items = listOf(a, b, c).map { QueueItem.local(it) }
        player.restore(SavedQueue(items, 1, 0.0, false, QueueSource.Page("album"), repeatScopeSize = 1))
        assertEquals(PlayerModel.QueueAddResult.ADDED, player.addToQueue(a, PlayerModel.QueuePlacement.END))
        assertEquals(listOf(a), player.upcomingSections.next.map { it.track })
        assertEquals(listOf(c), player.upcomingSections.recommended.map { it.track })
        assertEquals(1, player.saved()!!.repeatScopeSize)
        assertEquals(b, player.currentTrack)
    }

    @Test fun anAlbumPlaysOnIntoItsAutomix() = runTest {
        val mixed = track("m")
        catalog.queueResult = { seed ->
            if (seed is QueueSeed.Automix) QueuePage(listOf(QueueItem.local(mixed, "mix.1")), next = CatalogContinuation("radio-2"), isInfinite = true)
            else QueuePage(listOf(a, b).map { QueueItem.local(it) }, 0, automix = QueueSeed.Automix("RDAMPLalbum", "p"))
        }
        val player = PlayerModel(catalog, LibraryActions(catalog, CatalogChanges(), backgroundScope), backgroundScope).also { it.mockClock = false }
        val source = QueueSource.Page("album", Route.ReleasePage("album-id"))
        player.play(a, listOf(a, b), source, playlistId = "OLAK5uy_album"); runCurrent()
        // Starting near the end of the album (2 songs) already brings the 자동 믹스, once.
        assertEquals(listOf("local.a", "local.b", "mix.1"), player.queue.map { it.id })
        assertEquals(listOf("local.b"), player.upcomingSections.next.map { it.id })
        assertEquals(listOf("mix.1"), player.upcomingSections.recommended.map { it.id })
        player.loadMoreQueue(); runCurrent()
        assertEquals(1, catalog.queueSeeds.count { it is QueueSeed.Automix })
        assertEquals(source, player.queueSource)
        player.next(); player.next()
        assertEquals(mixed, player.currentTrack)
        assertEquals(source, player.queueSource)
    }

    @Test fun unknownDurationDoesNotRewindOnSeekOrSwitch() = runTest {
        val player = player(a)
        val song = QueueVariant(a.copy(duration = null), MediaKind.SONG)
        val video = QueueVariant(b.copy(duration = null), MediaKind.OFFICIAL_VIDEO)
        player.restore(SavedQueue(listOf(QueueItem("entry", song, video)), 0, 0.0, false, null))
        player.seek(42.0)
        assertEquals(42.0, player.position, 0.0)
        player.showVideo(true)
        assertEquals(42.0, player.position, 0.0)
    }
}
