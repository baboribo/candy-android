package dev.ema.musicprototype.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.data.lyrics.CandyLookup
import dev.ema.musicprototype.data.lyrics.CandyLyricsSource
import dev.ema.musicprototype.domain.Fixtures
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.playback.SavedQueue
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.navigation.Navigator
import dev.ema.musicprototype.app.PlayerSide
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.MusicTheme
import dev.ema.musicprototype.ui.theme.WindowLayout
import dev.ema.musicprototype.ui.theme.widthClassOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Unfolding with 가사 open used to crash. The header glide is a lookahead animation; a fold
 * resizes that window from the outside, and the animation then reads coordinates of a detached
 * node. These cover a resize while the glide is still running, a settled resize across the
 * width classes (folded, unfolded Fold, wide), and saving the composition as an activity recreate does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-mdpi")
class LyricsFoldTest {
    @get:Rule val compose = createComposeRule()

    @Config(qualifiers = "w900dp-h800dp-mdpi")
    @Test fun artworkAndTransportKeepTheirIdentityAcrossUnfoldAndPaneMotion() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        var width by mutableStateOf(444.dp)
        var height by mutableStateOf(701.dp)
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(width.value.toInt()))) {
                MusicTheme { Box(Modifier.requiredSize(width,height)) { NowPlayingScreen({}) } }
            }
        }
        val media = compose.onNodeWithTag("player-media")
        val transport = compose.onNodeWithTag("player-transport")
        val mediaId = media.fetchSemanticsNode().id
        val transportId = transport.fetchSemanticsNode().id
        compose.runOnIdle { width=870.dp; height=657.dp }
        media.assertIsDisplayed()
        val solo = media.fetchSemanticsNode().boundsInRoot
        assertEquals(mediaId,media.fetchSemanticsNode().id)
        assertEquals(transportId,transport.fetchSemanticsNode().id)
        compose.mainClock.autoAdvance=false
        try {
            compose.onNodeWithContentDescription("다음 트랙").performClick()
            compose.mainClock.advanceTimeBy(96)
            val moving=media.fetchSemanticsNode().boundsInRoot
            compose.mainClock.advanceTimeBy(400)
            val right=media.fetchSemanticsNode().boundsInRoot
            assertTrue(right.left>solo.left)
            assertTrue(moving.left>solo.left && moving.left<right.left)
            assertTrue(moving.width<solo.width && moving.width>right.width)
            assertEquals(mediaId,media.fetchSemanticsNode().id)
            assertEquals(transportId,transport.fetchSemanticsNode().id)
        } finally { compose.mainClock.autoAdvance=true }
    }

    @Test fun resizeWhileTheHeaderIsStillMoving() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true, fixtureLyrics = finder {})
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        var width by mutableStateOf(400.dp)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val widthClass = widthClassOf(width.value.toInt())
            CompositionLocalProvider(
                LocalGraph provides graph,
                LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClass),
            ) {
                MusicTheme { Box(Modifier.requiredSize(width, 800.dp)) { NowPlayingScreen({}) } }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription("가사").performClick()
        // The art is mid-way to the header. A fold arrives before that animation settles.
        compose.mainClock.advanceTimeBy(32)
        width = 780.dp
        compose.mainClock.advanceTimeByFrame()
        width = 1000.dp
        compose.mainClock.advanceTimeByFrame()
        width = 400.dp
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun lyricsSurviveUnfoldResizeAndStateRestoration() {
        val finds = intArrayOf(0)
        val graph = AppGraph(
            ApplicationProvider.getApplicationContext(),
            useFixtures = true,
            fixtureLyrics = finder { finds[0]++ },
        )
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        var width by mutableStateOf(444.dp)
        var height by mutableStateOf(701.dp)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            val widthClass = widthClassOf(width.value.toInt())
            CompositionLocalProvider(
                LocalGraph provides graph,
                LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClass),
            ) {
                MusicTheme {
                    Box(Modifier.requiredSize(width, height)) { NowPlayingScreen({}) }
                }
            }
        }
        compose.onNodeWithContentDescription("가사").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()
        val foundBeforeResize = finds[0]

        compose.runOnIdle { width = 870.dp; height = 657.dp }
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()

        compose.runOnIdle { width = 522.dp; height = 463.dp }
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()

        compose.runOnIdle { width = 444.dp; height = 701.dp }
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithText(LINE).assertIsDisplayed()
        // The lines already on screen are not fetched again when the window changes size.
        check(finds[0] == foundBeforeResize) { "lyrics were fetched again (${finds[0]} vs $foundBeforeResize)" }
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun emptyLyricsStaySelectedThroughRepeatedPressesAndRestoration() {
        val noLyrics = LyricsFinder(emptyList(), object : LyricsSource {
            override val name = "Service"
            override suspend fun find(query: LyricsQuery): Lyrics? = null
        })
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true, fixtureLyrics = noLyrics)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            CompositionLocalProvider(
                LocalGraph provides graph,
                LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(870)),
            ) {
                MusicTheme { Box(Modifier.requiredSize(870.dp, 657.dp)) { NowPlayingScreen({}) } }
            }
        }
        val lyricsTab = compose.onNodeWithText("가사")
        val lyricsAction = compose.onNodeWithContentDescription("가사")
        val queueHeader = compose.onNodeWithText("재생 중인 곳")
        val emptyLyrics = compose.onNodeWithText("이 곡은 가사가 없어요")

        compose.onNodeWithContentDescription("다음 트랙").performClick()
        lyricsTab.performTouchInput { click() }.assertIsSelected()
        emptyLyrics.assertIsDisplayed()
        queueHeader.assertDoesNotExist()
        repeat(2) {
            lyricsTab.performTouchInput { click() }.assertIsSelected()
            emptyLyrics.assertIsDisplayed()
            lyricsAction.performTouchInput { click() }.assertIsNotSelected()
            lyricsTab.assertDoesNotExist()
            emptyLyrics.assertDoesNotExist()
            compose.runOnIdle { assertEquals(PlayerSide.NONE, graph.settings.playerSide.value) }
            lyricsAction.performTouchInput { click() }.assertIsSelected()
            lyricsTab.assertIsSelected()
            emptyLyrics.assertIsDisplayed()
        }
        restoration.emulateSavedInstanceStateRestore()
        lyricsTab.assertIsSelected()
        emptyLyrics.assertIsDisplayed()
        compose.runOnIdle { assertEquals(PlayerSide.LYRICS, graph.settings.playerSide.value) }

        compose.onNodeWithText("대기열").performTouchInput { click() }.assertIsSelected()
        queueHeader.assertIsDisplayed()
        lyricsAction.performTouchInput { click() }.assertIsSelected()
        emptyLyrics.assertIsDisplayed()
        lyricsAction.performTouchInput { click() }.assertIsNotSelected()
        lyricsTab.assertDoesNotExist()
        emptyLyrics.assertDoesNotExist()
        compose.runOnIdle { assertEquals(PlayerSide.NONE, graph.settings.playerSide.value) }
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun switchingFromLoadingLyricsKeepsQueueAndReusesThePrefetch() {
        val answer = CompletableDeferred<Lyrics>()
        var reads = 0
        val finder = LyricsFinder(emptyList(), object : LyricsSource {
            override val name = "Service"
            override suspend fun find(query: LyricsQuery): Lyrics {
                reads++
                return answer.await()
            }
        })
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true, fixtureLyrics = finder)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        var open by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(
                LocalGraph provides graph,
                LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(870)),
            ) {
                MusicTheme {
                    Box(Modifier.requiredSize(870.dp, 657.dp)) {
                        if (open) NowPlayingScreen({ open = false })
                    }
                }
            }
        }
        val lyricsTab = compose.onNodeWithText("가사")
        val queueTab = compose.onNodeWithText("대기열")
        val queueHeader = compose.onNodeWithText("재생 중인 곳")
        val loading = compose.onNodeWithText("Service 가사 받는 중")
        // The request starts before the listener opens the lyrics.
        compose.runOnIdle { assertEquals(1, reads) }
        compose.onNodeWithContentDescription("다음 트랙").performClick()
        lyricsTab.performTouchInput { click() }.assertIsSelected()
        loading.assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, reads) }
        queueTab.performTouchInput { click() }.assertIsSelected()
        queueHeader.assertIsDisplayed()
        compose.runOnIdle { answer.complete(Lyrics.plain(LINE, "Service")) }
        queueTab.assertIsSelected()
        queueHeader.assertIsDisplayed()
        compose.onNodeWithText(LINE).assertDoesNotExist()
        compose.runOnIdle { assertEquals(PlayerSide.QUEUE, graph.settings.playerSide.value) }

        lyricsTab.performTouchInput { click() }.assertIsSelected()
        compose.onNodeWithText(LINE).assertIsDisplayed()
        // Re-entering checks Candy but the already fetched external original is reused.
        compose.runOnIdle { assertEquals(1, reads) }
        compose.runOnIdle { assertEquals(PlayerSide.LYRICS, graph.settings.playerSide.value) }

        compose.onNodeWithContentDescription("플레이어 접기").performClick()
        compose.onNodeWithText(LINE).assertDoesNotExist()
        compose.runOnIdle { open = true }
        lyricsTab.assertIsSelected()
        compose.onNodeWithText(LINE).assertIsDisplayed()
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun theChosenQueueSurvivesFoldingAndReopeningTheWidePlayer() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        val onlyTrack = Fixtures.tracks[1]
        graph.player.play(onlyTrack, listOf(onlyTrack), QueueSource.Page("Midnight Mail"))
        val navigator = Navigator()
        var width by mutableStateOf(870.dp)
        var height by mutableStateOf(657.dp)
        var open by mutableStateOf(true)
        compose.setContent {
            val layout = WindowLayout(widthClassOf(width.value.toInt()))
            CompositionLocalProvider(
                LocalGraph provides graph,
                LocalNavigator provides navigator,
                LocalWindowLayout provides layout,
            ) {
                MusicTheme {
                    Box(Modifier.requiredSize(width, height)) {
                        if (open) NowPlayingScreen({ open = false })
                    }
                }
            }
        }
        val queueAction = compose.onNodeWithContentDescription("다음 트랙")
        val queueTab = compose.onNodeWithText("대기열")
        val queueHeader = compose.onNodeWithText("재생 중인 곳")
        val lyricsAction = compose.onNodeWithContentDescription("가사")

        queueAction.performTouchInput { click() }.assertIsSelected()
        queueHeader.assertIsDisplayed()
        compose.runOnIdle { assertEquals(PlayerSide.QUEUE, graph.settings.playerSide.value) }

        compose.runOnIdle { width = 444.dp; height = 701.dp }
        queueHeader.assertIsDisplayed()
        compose.onNodeWithContentDescription("반복").assertIsDisplayed()
        compose.runOnIdle { width = 870.dp; height = 657.dp }
        queueHeader.assertIsDisplayed()

        compose.onNodeWithContentDescription("플레이어 접기").performClick()
        queueHeader.assertDoesNotExist()
        compose.runOnIdle { open = true }
        queueHeader.assertIsDisplayed()
        repeat(2) {
            queueTab.performTouchInput { click() }.assertIsSelected()
            compose.onNodeWithText("다음 곡이 없습니다").assertIsDisplayed()
            queueAction.performTouchInput { click() }.assertIsNotSelected()
            queueTab.assertDoesNotExist()
            queueHeader.assertDoesNotExist()
            compose.runOnIdle { assertEquals(PlayerSide.NONE, graph.settings.playerSide.value) }
            queueAction.performTouchInput { click() }.assertIsSelected()
            queueTab.assertIsSelected()
            queueHeader.assertIsDisplayed()
        }
        compose.runOnIdle { assertEquals(PlayerSide.QUEUE, graph.settings.playerSide.value) }

        // Sample data has no lyrics provider. Its lyrics tab still opens and stays selected.
        compose.onNodeWithText("가사").performTouchInput { click() }.assertIsSelected()
        compose.onNodeWithText("이 곡은 가사가 없어요").assertIsDisplayed()
        queueHeader.assertDoesNotExist()
        lyricsAction.performTouchInput { click() }.assertIsNotSelected()
        queueHeader.assertDoesNotExist()
        compose.onNodeWithText("가사").assertDoesNotExist()
        compose.onNodeWithContentDescription("왼쪽 패널 닫기").assertDoesNotExist()
        compose.runOnIdle { assertEquals(PlayerSide.NONE, graph.settings.playerSide.value) }
    }

    @Test fun reopeningLyricsRevalidatesCandyAndNeverKeepsTheOldVisibleBody() {
        var reads = 0
        var candy = CandyLookup(lyrics = Lyrics.plain((0..49).joinToString("\n") { "previous Candy body $it" }, "Candy"))
        val finder = LyricsFinder(
            emptyList(), { Lyrics.plain((0..49).joinToString("\n") { "external original $it" }, "LRCLIB") },
            CandyLyricsSource { reads++; candy },
        )
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true, fixtureLyrics = finder)
        graph.player.mockClock = false
        graph.player.play(Fixtures.tracks[1], Fixtures.tracks.take(4), QueueSource.Page("Midnight Mail"))
        var open by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                MusicTheme {
                    val viewport = rememberLyricsViewportState(graph.player)
                    if (open) LyricsView(graph.player, viewportState = viewport)
                }
            }
        }
        compose.onNodeWithText("previous Candy body 0").assertIsDisplayed()
        lyricOrQueueList().performScrollToIndex(20)
        compose.onNodeWithText("previous Candy body 20").assertIsDisplayed()
        val previousReads = reads
        compose.runOnIdle { open = false; candy = CandyLookup(blocked = true) }
        compose.waitForIdle()
        compose.runOnIdle { open = true }
        compose.onNodeWithText("external original 0").assertIsDisplayed()
        assertEquals(0, scrollPosition().toInt())
        compose.onNodeWithText("previous Candy body 20").assertDoesNotExist()
        check(reads > previousReads) { "Candy was not revalidated on reopening" }
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun longPlainLyricsKeepTheirScrolledLineAcrossFoldAndRestoration() {
        val graph = AppGraph(
            ApplicationProvider.getApplicationContext(), useFixtures = true,
            fixtureLyrics = LyricsFinder(emptyList(), LyricsSource { query ->
                Lyrics.plain((0..79).joinToString("\n") { "${query.videoId} · 정적 가사 $it" }, "Test")
            }),
        )
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        val tracks = Fixtures.tracks.take(2)
        graph.player.restore(SavedQueue(tracks.map { QueueItem.local(it) }, 0, 0.0, false, QueueSource.Page("긴 가사")))
        var width by mutableStateOf(444.dp)
        var height by mutableStateOf(701.dp)
        val restoration = StateRestorationTester(compose)
        val navigator = Navigator()
        restoration.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(width.value.toInt()))) {
                MusicTheme { Box(Modifier.requiredSize(width, height)) { NowPlayingScreen({}) } }
            }
        }
        compose.onNodeWithContentDescription("가사").performClick()
        compose.onNodeWithText("${tracks[0].id} · 정적 가사 0").assertIsDisplayed()
        lyricOrQueueList().performScrollToIndex(20)
        compose.onNodeWithText("${tracks[0].id} · 정적 가사 20").assertIsDisplayed()
        val before = scrollPosition().toInt()
        assertTrue("Scroll must move well away from the first line: $before", before >= 10)
        for ((w, h) in listOf(870.dp to 657.dp, 522.dp to 463.dp, 444.dp to 701.dp)) {
            compose.runOnIdle { width = w; height = h }
            compose.onNodeWithText("${tracks[0].id} · 정적 가사 20").assertIsDisplayed()
            assertEquals(before, scrollPosition().toInt())
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("${tracks[0].id} · 정적 가사 20").assertIsDisplayed()
        assertEquals(before, scrollPosition().toInt())
        compose.runOnIdle { graph.player.next() }
        compose.onNodeWithText("${tracks[1].id} · 정적 가사 0").assertIsDisplayed()
        assertEquals(0, scrollPosition().toInt())
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun longQueueKeepsScrolledEntryAcrossFoldAndRestoration() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        val items = (0..69).map { i ->
            QueueItem.local(Fixtures.tracks[3].copy(id = "queue-$i", title = "긴 대기열 $i"))
        }
        graph.player.restore(SavedQueue(items, 0, 0.0, false, QueueSource.Page("긴 대기열")))
        var width by mutableStateOf(444.dp)
        var height by mutableStateOf(701.dp)
        val restoration = StateRestorationTester(compose)
        val navigator = Navigator()
        restoration.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(width.value.toInt()))) {
                MusicTheme { Box(Modifier.requiredSize(width, height)) { NowPlayingScreen({}) } }
            }
        }
        compose.onNodeWithContentDescription("다음 트랙").performClick()
        lyricOrQueueList().performScrollToKey(items[21].id)
        compose.onNodeWithText("긴 대기열 21").assertIsDisplayed()
        val before = scrollPosition().toInt()
        assertTrue("Scroll must move well away from the first row: $before", before >= 10)
        for ((w, h) in listOf(870.dp to 657.dp, 522.dp to 463.dp, 444.dp to 701.dp)) {
            compose.runOnIdle { width = w; height = h }
            compose.onNodeWithText("긴 대기열 21").assertIsDisplayed()
            assertEquals(before, scrollPosition().toInt())
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("긴 대기열 21").assertIsDisplayed()
        assertEquals(before, scrollPosition().toInt())
    }

    @Config(qualifiers = "w900dp-h720dp-mdpi")
    @Test fun manuallyScrolledTimedLyricsDoNotImmediatelyFollowOnUnfold() {
        val track = Fixtures.tracks[3]
        val graph = AppGraph(
            ApplicationProvider.getApplicationContext(), useFixtures = true,
            fixtureLyrics = LyricsFinder(listOf(LyricsSource {
                Lyrics((0..79).map { Lyrics.Line("수동 스크롤 가사 $it", it * 1_000L) }, true, "Test")
            }), LyricsSource { null }),
        )
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.player.mockClock = false
        graph.player.restore(SavedQueue(listOf(QueueItem.local(track)), 0, 0.0, false, null))
        val navigator = Navigator()
        var width by mutableStateOf(444.dp)
        var height by mutableStateOf(701.dp)
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides navigator,
                LocalWindowLayout provides WindowLayout(widthClassOf(width.value.toInt()))) {
                MusicTheme { Box(Modifier.requiredSize(width, height)) { NowPlayingScreen({}) } }
            }
        }
        compose.onNodeWithContentDescription("가사").performClick()
        compose.onNodeWithText("수동 스크롤 가사 0").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            lyricOrQueueList().performTouchInput { swipeUp(durationMillis = 700) }
            compose.mainClock.advanceTimeBy(400)
            val before = scrollPosition().toInt()
            assertTrue("Manual drag must leave the first line", before > 0)
            compose.runOnIdle { width = 870.dp; height = 657.dp }
            compose.mainClock.advanceTimeBy(400)
            assertTrue("Unfolding during manual reading must not jump to the sung line", scrollPosition().toInt() > 0)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun viewportIdentityAndFollowDeadlineBelongToOneDocument() {
        val original = Lyrics.plain("one\ntwo", "Candy")
        val key = lyricsViewportKey("song", original)
        assertNotEquals(key, lyricsViewportKey("other song", original))
        assertNotEquals(key, lyricsViewportKey("song", original.copy(source = "LRCLIB")))
        assertNotEquals(key, lyricsViewportKey("song", Lyrics.plain("one\nchanged", "Candy")))
        val state = LyricsViewportState()
        val view = state.prepare(key)
        state.commit(view)
        view.pauseFollowing()
        assertEquals(3000L, view.remainingPause(3000L, nowMs = 1000L))
        assertSame(view, state.prepare(key))
        assertTrue(!view.following)
        assertEquals(1800L, state.prepare(key).remainingPause(3000L, nowMs = 2200L))
        assertEquals(0L, view.remainingPause(3000L, nowMs = 4000L))
        view.resumeFollowing()
        assertTrue(view.following)
        val changed = state.prepare(lyricsViewportKey("song", original.copy(source = "LRCLIB")))
        assertNotSame(view, changed)
        assertTrue(changed.following)
        assertEquals(0, changed.list.firstVisibleItemIndex)
        state.commit(changed)
        assertNotSame(view, state.prepare(key))
        state.clear()
        assertNotSame(changed, state.prepare(changed.identity))
    }

    private fun lyricOrQueueList() = compose.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex),
    )

    private fun scrollPosition(): Float =
        lyricOrQueueList().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun finder(onFind: () -> Unit) = LyricsFinder(
        timed = listOf(object : LyricsSource {
            override val name = "Test"
            override suspend fun find(query: LyricsQuery): Lyrics? {
                onFind()
                return Lyrics(
                    listOf(Lyrics.Line(LINE, 0), Lyrics.Line("다음 줄", 4_000)),
                    synced = true,
                    source = "Test",
                )
            }
        }),
        service = object : LyricsSource {
            override val name = "Service"
            override suspend fun find(query: LyricsQuery) = null
        },
    )

    private companion object {
        const val LINE = "접힌 밤의 가사"
    }
}
