package dev.ema.musicprototype.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import dev.ema.musicprototype.ui.LocalSnackbarHost
import dev.ema.musicprototype.ui.components.AppSheet
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.activity.ComponentDialog
import org.robolectric.shadows.ShadowDialog
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.app.PlayerSide
import dev.ema.musicprototype.data.lyrics.CandyLookup
import dev.ema.musicprototype.data.lyrics.CandyLyricsSource
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.domain.Fixtures
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsExtras
import dev.ema.musicprototype.domain.LyricsSource
import dev.ema.musicprototype.domain.lyricsQuery
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.playback.SavedQueue
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.navigation.Navigator
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.MusicTheme
import dev.ema.musicprototype.ui.theme.WindowLayout
import dev.ema.musicprototype.ui.theme.widthClassOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w444dp-h701dp-450dpi")
class PlayerMenuTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val sheet = hasTestTag("player-menu-sheet")
    private val snacks = SnackbarHostState()
    private fun menuText(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(sheet))
    private fun openMenu() {
        compose.onNodeWithContentDescription("곡 옵션").performClick()
        compose.onNodeWithTag("player-menu-sheet").assertIsDisplayed()
    }
    private fun lyricsMenu() { openMenu(); menuText("가사").performClick() }

    private fun show(finder: LyricsFinder?, width: Int = 444, height: Int = 701, onCollapse: () -> Unit = {}): AppGraph {
        val graph = AppGraph(context, useFixtures = true, fixtureLyrics = finder)
        graph.settings.playerSide.value = PlayerSide.NONE
        graph.settings.showReadings.value = true
        graph.settings.showTranslation.value = true
        graph.player.mockClock = false
        val tracks = Fixtures.tracks.take(2)
        graph.player.restore(SavedQueue(tracks.map { QueueItem.local(it) }, 0, 0.0, false, QueueSource.Page("Menu test")))
        val nav = Navigator()
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides nav,
                LocalSnackbarHost provides snacks, LocalWindowLayout provides WindowLayout(widthClassOf(width))) {
                MusicTheme { Box(Modifier.requiredSize(width.dp, height.dp)) { NowPlayingScreen(onCollapse) } }
            }
        }
        compose.waitForIdle()
        return graph
    }

    @Test fun prefetchSharesLookupWithSettingsAndLyricsAndCopiesCurrentText() {
        var reads = 0
        val answer = CompletableDeferred<Lyrics>()
        val graph = show(LyricsFinder(emptyList(), LyricsSource { reads++; answer.await() }))
        compose.runOnIdle { assertEquals(1, reads) }
        openMenu()
        menuText("다음에 재생").assertIsEnabled()
        menuText("대기열 끝에 추가").assertIsEnabled()
        menuText("곡 정보").assertDoesNotExist()
        menuText("공유").assertIsDisplayed()
        menuText("믹스 시작").assertIsDisplayed()
        menuText("가사").performClick()
        menuText("한글 발음 보기").assertIsNotEnabled()
        menuText("번역 보기").assertIsNotEnabled()
        menuText("가사 복사").assertIsNotEnabled()
        compose.runOnIdle { answer.complete(Lyrics.plain("원문 테스트", "Service")) }
        menuText("한글 발음 보기").assertIsOn()
        menuText("번역 보기").performClick().assertIsOff()
        compose.runOnIdle { assertFalse(graph.settings.showTranslation.value); assertEquals(1, reads) }
        menuText("가사 복사").performClick()
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        assertEquals("원문 테스트", context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString())
        compose.onNodeWithContentDescription("가사").performClick()
        compose.onNodeWithText("원문 테스트").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, reads) }
        compose.onNodeWithContentDescription("발음·번역 보기").assertDoesNotExist()
    }

    @Test fun reenteringMenuRevalidatesCandyAndPreservesOnlyHumanExtras() {
        var reads = 0
        var candy = CandyLookup(lyrics = Lyrics.plain("이전 Candy 본문", "Candy"))
        val finder = LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("외부 원문", "Service") }, CandyLyricsSource { reads++; candy })
        show(finder)
        lyricsMenu()
        menuText("가사 복사").assertIsEnabled()
        val before = reads
        compose.onNodeWithContentDescription("뒤로").performClick()
        menuText("공유").assertIsDisplayed()
        compose.runOnIdle { candy = CandyLookup(blocked = true) }
        menuText("가사").performClick()
        menuText("한글 발음 보기").assertIsNotEnabled()
        menuText("번역 보기").assertIsNotEnabled()
        menuText("가사 복사").performClick()
        // Clipboard writes now run after the real sheet's hide animation.
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        assertEquals("외부 원문", context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString())
        assertTrue(reads > before)
    }

    @Test fun completedCandyPrefetchIsRevalidatedOnFirstLyricsEntry() {
        var reads = 0
        var candy = CandyLookup(lyrics = Lyrics.plain("차단 전 Candy 원문", "Candy"))
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("외부 원문", "Service") },
            CandyLyricsSource { reads++; candy }))
        compose.runOnIdle {
            assertEquals(1, reads)
            candy = CandyLookup(blocked = true)
        }
        lyricsMenu()
        menuText("가사 복사").assertIsEnabled()
        menuText("한글 발음 보기").assertIsNotEnabled()
        menuText("번역 보기").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(2, reads) }
        menuText("가사 복사").performClick()
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        assertEquals("외부 원문", context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun activeConsumerSharesInFlightCandyPrefetch() {
        var reads = 0
        val answer = CompletableDeferred<CandyLookup>()
        show(LyricsFinder(emptyList(), LyricsSource { null }, CandyLyricsSource { reads++; answer.await() }))
        compose.runOnIdle { assertEquals(1, reads) }
        lyricsMenu()
        menuText("가사 복사").assertIsNotEnabled()
        compose.runOnIdle { answer.complete(CandyLookup(lyrics = Lyrics.plain("Candy 원문", "Candy"))) }
        menuText("가사 복사").assertIsEnabled()
        compose.runOnIdle { assertEquals(1, reads) }
    }

    @Test fun invalidationDuringCopyHideDoesNotPublishStaleLyrics() {
        val graph = AppGraph(context, useFixtures = true)
        graph.player.mockClock = false
        graph.player.restore(SavedQueue(listOf(QueueItem.local(Fixtures.tracks.first())), 0, 0.0, false, QueueSource.Page("Menu test")))
        val session = PlayerLyricsSession(graph.player.currentItem!!.lyricsQuery(), "Candy", true, revalidatePrefetch = true)
        session.access(true)
        session.found = Found.Some(Lyrics.plain("이전 가사", "Candy"))
        val clipboard = context.getSystemService(ClipboardManager::class.java)!!
        var open by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNavigator provides Navigator(),
                LocalWindowLayout provides WindowLayout(widthClassOf(444))) {
                MusicTheme {
                    if (open) PlayerMenuSheet(graph.player, session, PlayerMenuPage.LYRICS, {}, { open = false })
                }
            }
        }
        menuText("가사 복사").assertIsEnabled()
        compose.runOnIdle { clipboard.setPrimaryClip(ClipData.newPlainText("test", "보존할 내용")) }
        compose.mainClock.autoAdvance = false
        try {
            menuText("가사 복사").performClick()
            compose.mainClock.advanceTimeBy(64)
            compose.runOnUiThread { session.retry() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        assertEquals("보존할 내용", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun automaticTrackChangeDismissesMenuAndCannotExposeOldLyrics() {
        val old = CompletableDeferred<Lyrics>()
        val firstId = Fixtures.tracks[0].id
        val finder = LyricsFinder(emptyList(), LyricsSource { query ->
            if (query.videoId == firstId) old.await() else Lyrics.plain("새 곡 원문", "Service")
        })
        val graph = show(finder)
        lyricsMenu()
        menuText("가사 복사").assertIsNotEnabled()
        compose.runOnIdle { graph.player.next(); old.complete(Lyrics.plain("이전 곡 원문", "Service")) }
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        lyricsMenu()
        menuText("가사 복사").assertIsEnabled().performClick()
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        assertEquals("새 곡 원문", context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun noLyricsAndOutsideDismissKeepOneMenu() {
        show(LyricsFinder(emptyList(), LyricsSource { null }))
        lyricsMenu()
        menuText("이 곡은 가사가 없어요").assertIsDisplayed()
        menuText("한글 발음 보기").assertIsNotEnabled()
        menuText("번역 보기").assertIsNotEnabled()
        menuText("가사 복사").assertIsNotEnabled()
        // Touch the actual native scrim above the panel, not a mock dismiss callback.
        compose.onNodeWithTag("player-menu-sheet").performTouchInput {
            click(Offset(center.x, -24.dp.toPx()))
        }
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        openMenu()
        menuText("가사").assertIsDisplayed()
        compose.onNodeWithContentDescription("뒤로").assertDoesNotExist()
    }

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun wideMenuAndLyricsStageUse440DpAndBackReturnsToRoot() {
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("가사 예시", "Service") }), 870, 657)
        openMenu()
        compose.onNodeWithTag("player-menu-sheet").assertWidthIsEqualTo(440.dp)
        compose.onNodeWithTag("player-menu-sheet").captureRoboImage("build/screenshots/phase2_4_inner_menu.png")
        menuText("가사").performClick()
        menuText("가사 복사").assertIsEnabled()
        compose.onNodeWithTag("player-menu-sheet").captureRoboImage("build/screenshots/phase2_4_inner_lyrics_settings.png")
        compose.onNodeWithContentDescription("뒤로").performClick()
        menuText("공유").assertIsDisplayed()
        compose.onNodeWithTag("player-menu-sheet").assertWidthIsEqualTo(440.dp)
    }

    @Test fun revisedSongMenuUsesSharedLeadingIconInsetAndOrder() {
        show(null)
        openMenu()
        val panel = compose.onNodeWithTag("player-menu-sheet").fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 62.dp.toPx() }
        val expected = listOf("가사", "다음에 재생", "대기열 끝에 추가", "좋아요", "믹스 시작", "공유")
        val positions = expected.map { label ->
            val text = compose.onNode(hasText(label) and hasAnyAncestor(sheet), useUnmergedTree = true)
                .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(panel.left + inset, text.left, 2f)
            menuText(label).assertHeightIsEqualTo(48.dp)
            text.top
        }
        assertTrue(positions.zipWithNext().all { (a, b) -> a < b })
        menuText("동영상 화질").assertDoesNotExist()
        menuText("곡 정보").assertDoesNotExist()
    }

    @Test fun compactMenuAndLyricsCapture() {
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("가사 예시", "Service") }))
        openMenu()
        compose.onNodeWithTag("player-menu-sheet").captureRoboImage("build/screenshots/phase2_4_cover_menu.png")
        menuText("가사").performClick()
        menuText("가사 복사").assertIsEnabled()
        compose.onNodeWithTag("player-menu-sheet").captureRoboImage("build/screenshots/phase2_4_cover_lyrics_settings.png")
    }

    @Config(qualifiers = "w522dp-h463dp-xhdpi")
    @Test fun qualityStageShowsOnlyEngineReportedOptionsAndUsesSameSheet() {
        var page by mutableStateOf(PlayerMenuPage.ROOT)
        var open by mutableStateOf(true)
        var chosen by mutableStateOf<Int?>(null)
        var actions = 0
        compose.setContent {
            MusicTheme {
                if (open) PlayerSheetStack(page, { page = it }, { open = false }, wide = true) { shown, dismiss ->
                    if (shown == PlayerMenuPage.ROOT) androidx.compose.material3.TextButton(onClick = { page = PlayerMenuPage.QUALITY }) { androidx.compose.material3.Text("화질 열기") }
                    else VideoQualityOptions(listOf(720, 360), 720, chosen) { height ->
                        dismiss { chosen = height; actions++ }
                    }
                }
            }
        }
        menuText("화질 열기").performClick()
        menuText("자동 (지금 720p)").assertIsSelected()
        menuText("720p").assertIsDisplayed()
        menuText("360p").assertIsDisplayed()
        menuText("1080p").assertDoesNotExist()
        compose.onNodeWithTag("player-menu-sheet").captureRoboImage("build/screenshots/phase2_4_narrow_quality_fixture.png")
        compose.onNodeWithContentDescription("뒤로").performClick()
        menuText("화질 열기").performClick()
        menuText("360p").performClick()
        compose.runOnIdle { assertEquals(360, chosen); assertEquals(1, actions) }
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
    }

    @Test fun gripFollowsFingerThenShortDragReturnsAndLongDragCloses() {
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("원문", "Service") }))
        openMenu()
        val panel = compose.onNodeWithTag("player-menu-sheet")
        val grip = compose.onNodeWithTag("player-menu-grip")
        val initial = panel.fetchSemanticsNode().positionInRoot.y
        val height = panel.fetchSemanticsNode().size.height.toFloat()
        compose.mainClock.autoAdvance = false
        try {
            grip.performTouchInput {
                down(center)
                moveBy(Offset(0f, 24.dp.toPx()), delayMillis = 200)
            }
            compose.mainClock.advanceTimeByFrame()
            assertTrue("Sheet must track the downward finger", panel.fetchSemanticsNode().positionInRoot.y > initial)
            grip.performTouchInput { advanceEventTime(200); up() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        panel.assertIsDisplayed()
        assertEquals(initial, panel.fetchSemanticsNode().positionInRoot.y, 2f)
        grip.performTouchInput {
            swipe(center, center + Offset(0f, height * .8f), durationMillis = 300)
        }
        panel.assertDoesNotExist()
        // Reopening must start at the root, not a remembered child stage.
        openMenu()
        menuText("가사").assertIsDisplayed()
    }

    @Test fun submenuBodySwipeClosesWholeSheetRatherThanPoppingAStage() {
        show(LyricsFinder(emptyList(), LyricsSource { null }))
        lyricsMenu()
        val panel = compose.onNodeWithTag("player-menu-sheet")
        val height = panel.fetchSemanticsNode().size.height.toFloat()
        compose.onNodeWithTag("player-menu-content").performTouchInput {
            swipe(Offset(center.x, 10.dp.toPx()), Offset(center.x, 10.dp.toPx() + height * .65f), durationMillis = 250)
        }
        panel.assertDoesNotExist()
        openMenu()
        menuText("공유").assertIsDisplayed()
    }

    @Config(qualifiers = "w522dp-h463dp-xhdpi")
    @Test fun longContentScrollsBeforeDraggingSheetAndHeaderStaysReachable() {
        var open by mutableStateOf(true)
        var page by mutableStateOf(PlayerMenuPage.QUALITY)
        compose.setContent {
            MusicTheme {
                if (open) PlayerSheetStack(page, { page = it }, { open = false }, wide = true) { _, _ ->
                    repeat(24) { index ->
                        Text("긴 항목 $index", Modifier.fillMaxWidth().height(48.dp))
                    }
                }
            }
        }
        val panel = compose.onNodeWithTag("player-menu-sheet")
        val content = compose.onNodeWithTag("player-menu-content")
        panel.assertIsDisplayed()
        val before = panel.fetchSemanticsNode().positionInRoot.y
        content.performTouchInput { swipeUp(durationMillis = 350) }
        val scroll = content.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("The content must actually scroll", scroll > 0f)
        assertEquals(before, panel.fetchSemanticsNode().positionInRoot.y, 2f)
        compose.onNodeWithContentDescription("뒤로").assertIsDisplayed()
        content.performTouchInput { swipeDown(durationMillis = 450) }
        panel.assertIsDisplayed()
        val height = panel.fetchSemanticsNode().size.height.toFloat()
        compose.onNodeWithTag("player-menu-grip").performTouchInput {
            swipe(center, center + Offset(0f, height * .7f), durationMillis = 250)
        }
        panel.assertDoesNotExist()
    }

    @Test fun closingActionMovesPanelDownBeforeRemovingIt() {
        var open by mutableStateOf(true)
        var actions = 0
        compose.setContent {
            MusicTheme {
                if (open) PlayerSheetStack(PlayerMenuPage.ROOT, {}, { open = false }, wide = false) { _, dismiss ->
                    Text("닫기 동작", Modifier.fillMaxWidth().height(64.dp).clickable { dismiss { actions++ } })
                    repeat(4) { Text("항목 $it", Modifier.height(48.dp)) }
                }
            }
        }
        val panel = compose.onNodeWithTag("player-menu-sheet")
        panel.assertIsDisplayed()
        val before = panel.fetchSemanticsNode().positionInRoot.y
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("닫기 동작").performClick()
            compose.mainClock.advanceTimeBy(80)
            val moving = panel.fetchSemanticsNode().positionInRoot.y
            assertTrue("Exit must move down, not up: $before -> $moving", moving > before)
            assertEquals(0, actions)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        panel.assertDoesNotExist()
        assertEquals(1, actions)
    }

    @Test fun modalBackDispatcherPopsChildThenDismissesSheetWithoutClosingPlayer() {
        var collapses = 0
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("원문", "Service") }), onCollapse = { collapses++ })
        lyricsMenu()
        // API 36's system gesture is not equivalent to Espresso's legacy injected
        // KEYCODE_BACK in Robolectric. Exercise the real modal's AndroidX
        // dispatcher here; OS gesture delivery still requires a device test.
        val dialog = compose.runOnIdle {
            val modal = ShadowDialog.getLatestDialog() as ComponentDialog
            assertTrue(modal.isShowing)
            modal.onBackPressedDispatcher.onBackPressed()
            modal
        }
        menuText("공유").assertIsDisplayed()
        compose.onNodeWithTag("player-menu-sheet").assertIsDisplayed()
        compose.runOnIdle {
            assertSame(dialog, ShadowDialog.getLatestDialog())
            assertTrue(dialog.isShowing)
            assertEquals(0, collapses)
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        compose.onNodeWithContentDescription("곡 옵션").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(dialog.isShowing)
            assertEquals(0, collapses)
        }
    }

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun floatingWideSheetCanBeDraggedAwayFromItsChildPage() {
        show(LyricsFinder(emptyList(), LyricsSource { Lyrics.plain("원문", "Service") }), 870, 657)
        lyricsMenu()
        val panel = compose.onNodeWithTag("player-menu-sheet")
        panel.assertWidthIsEqualTo(440.dp)
        val height = panel.fetchSemanticsNode().size.height.toFloat()
        compose.onNodeWithTag("player-menu-grip").performTouchInput {
            swipe(center, center + Offset(0f, height * .8f), durationMillis = 300)
        }
        panel.assertDoesNotExist()
        openMenu()
        menuText("공유").assertIsDisplayed()
    }

    @Test fun duplicateMenuInsertionRequiresOneMoreIntentionalTap() {
        val graph = show(null)
        val track = Fixtures.tracks.first()
        openMenu()
        menuText("다음에 재생").performClick()
        compose.runOnIdle {
            assertEquals(1, graph.player.upcoming.count { it.track.id == track.id })
        }
        openMenu()
        menuText("다음에 재생").performClick()
        compose.runOnIdle {
            assertEquals(1, graph.player.upcoming.count { it.track.id == track.id })
            assertTrue(snacks.currentSnackbarData?.visuals?.message.orEmpty().contains("이미 대기열에"))
        }
        openMenu()
        menuText("다음에 재생").performClick()
        compose.runOnIdle {
            val duplicates = graph.player.upcoming.filter { it.track.id == track.id }
            assertEquals(2, duplicates.size)
            assertEquals(2, duplicates.map { it.id }.distinct().size)
        }
    }

    @Test fun leftSwipeRemovesNextRowAndUndoRestoresItSettled() {
        val graph = show(null)
        val next = graph.player.upcoming.first()
        compose.onNodeWithContentDescription("다음 트랙").performClick()
        val row = compose.onNodeWithTag("queue-entry-${next.id}")
        row.assertIsDisplayed()
        row.performTouchInput { swipeRight(durationMillis = 350) }
        compose.runOnIdle { assertTrue(graph.player.upcoming.any { it.id == next.id }) }
        row.performTouchInput { swipeLeft(durationMillis = 350) }
        row.assertDoesNotExist()
        compose.runOnIdle {
            assertFalse(graph.player.upcoming.any { it.id == next.id })
            assertEquals(Fixtures.tracks.first().id, graph.player.currentTrack?.id)
            assertEquals("되돌리기", snacks.currentSnackbarData?.visuals?.actionLabel)
        }
        compose.onNodeWithText("되돌리기").assertIsDisplayed().performClick()
        row.assertIsDisplayed()
        compose.runOnIdle { assertTrue(graph.player.upcoming.any { it.id == next.id }) }
    }

    @Test fun handleDragScrollsBeyondInitiallyVisibleRowsAndPreservesCurrent() {
        val graph = show(null)
        val tracks = (0 until 32).map { i ->
            Fixtures.tracks.first().copy(id = "long-$i", title = "긴 대기열 $i")
        }
        val items = tracks.map { QueueItem.local(it) }
        compose.runOnIdle {
            graph.player.restore(SavedQueue(items, 0, 12.0, false, QueueSource.Page("Long queue")))
        }
        compose.onNodeWithContentDescription("다음 트랙").performClick()
        val list = compose.onNodeWithTag("player-queue-list")
        list.performScrollToKey(items[1].id)
        val handle = compose.onNodeWithTag("queue-handle-${items[1].id}", useUnmergedTree = true).assertIsDisplayed()
        val bounds = list.fetchSemanticsNode().boundsInRoot
        val start = handle.fetchSemanticsNode().boundsInRoot.center - bounds.topLeft
        val bottom = Offset(start.x, bounds.height - 3f)
        compose.mainClock.autoAdvance = false
        try {
            list.performTouchInput { down(start); moveTo(bottom, delayMillis = 250) }
            compose.mainClock.advanceTimeBy(2600)
            list.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(400)
        } finally { compose.mainClock.autoAdvance = true }
        compose.runOnIdle {
            assertEquals(items[0].id, graph.player.currentItem?.id)
            assertEquals(12.0, graph.player.position, 0.0)
            assertTrue("Drag should reach rows beyond the first viewport", graph.player.queue.indexOfFirst { it.id == items[1].id } >= 5)
            assertEquals(items.map { it.id }.toSet(), graph.player.queue.map { it.id }.toSet())
        }
    }

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun plainSheetUsesSameWideWidthAndGripAsPlayerMenu() {
        var open by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalWindowLayout provides WindowLayout(widthClassOf(870))) {
                MusicTheme {
                    if (open) AppSheet({ open = false }) { Text("공통 시트") }
                }
            }
        }
        val panel = compose.onNodeWithTag("app-sheet")
        panel.assertWidthIsEqualTo(440.dp)
        compose.onNodeWithTag("app-sheet-grip").assertIsDisplayed()
        panel.captureRoboImage("build/screenshots/phase2_5_shared_inner_sheet.png")
        compose.runOnIdle { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        panel.assertDoesNotExist()
    }

    @Test fun blockedHumanFieldsRemainIndependentAndCopyUsesDisplayedTranslation() {
        val body = Lyrics.plain("main", "Candy").copy(aiBlocked = true,
            extras = LyricsExtras(1, listOf(LyricsExtras.Line(emptyList(), "사람 번역"))))
        assertFalse(body.canShowReadings())
        assertTrue(body.canShowTranslation())
        assertEquals("main\n사람 번역", body.copyableText(true))
        assertEquals("main", body.copyableText(false))
        val readingOnly = body.copy(extras = LyricsExtras(1,
            listOf(LyricsExtras.Line(listOf(LyricsExtras.Piece("main", "메인")), ""))))
        assertTrue(readingOnly.canShowReadings())
        assertFalse(readingOnly.canShowTranslation())
    }
}
