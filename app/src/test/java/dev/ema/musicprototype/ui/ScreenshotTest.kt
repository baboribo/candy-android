package dev.ema.musicprototype.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.app.AppSettings
import dev.ema.musicprototype.app.PlayerSide
import dev.ema.musicprototype.app.SettingsCategory
import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.playback.SleepTimerState
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.domain.Fixtures
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.playback.SavedQueue
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.ui.theme.MusicTheme
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.player.MarqueeTitle
import dev.ema.musicprototype.ui.player.Position
import dev.ema.musicprototype.ui.player.Transport
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Renders the app on fixtures for review (no emulator) at the three window widths Material
 * defines: Compact (the folded Fold), Medium (the unfolded Fold) and Expanded (tablets), with
 * something playing. Images go to build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun show(
        dark: Boolean = false,
        playing: Boolean = true,
        fixtureLyrics: LyricsFinder? = null,
        resultOwner: ActivityResultRegistryOwner? = null,
        configure: (AppGraph) -> Unit = {},
    ): AppGraph {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true, fixtureLyrics = fixtureLyrics)
        configure(graph)
        if (playing) graph.player.play(Fixtures.tracks[3], Fixtures.tracks.take(6), QueueSource.Page("Midnight Mail", Route.ReleasePage("midnight-mail")))
        compose.setContent {
            MusicTheme {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    if(resultOwner==null) AppShell(graph)
                    else CompositionLocalProvider(LocalActivityResultRegistryOwner provides resultOwner) { AppShell(graph) }
                }
            }
        }
        compose.waitForIdle()
        return graph
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    private fun tap(text: String) { compose.onAllNodesWithText(text).onFirst().performClick(); compose.waitForIdle() }
    private fun openPlayer() {
        compose.onNodeWithContentDescription("플레이어 열기", substring = true).performClick()
        compose.waitForIdle()
    }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun coverSleepTimerPersistsWhenPlayerClosesAndCancelsFromSheet() {
        val graph=show { it.player.mockClock=false }
        openPlayer()
        compose.onNodeWithTag("player-sleep-timer").assertIsDisplayed().performClick()
        compose.onNodeWithTag("sleep-preset-15").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("sleep-timer-start").assertIsDisplayed()
        compose.onNodeWithTag("sleep-timer-sheet-content").captureRoboImage("build/screenshots/phase2_6_sleep_cover.png")
        compose.onNodeWithTag("sleep-timer-start").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(15,(graph.player.sleepTimer.state as SleepTimerState.Timed).minutes) }
        compose.onNodeWithContentDescription("플레이어 접기").performClick()
        compose.waitForIdle()
        openPlayer()
        compose.onNodeWithTag("player-sleep-timer").performClick()
        compose.onNodeWithTag("sleep-timer-status").assertIsDisplayed()
        compose.onNodeWithTag("sleep-timer-cancel").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(SleepTimerState.Off,graph.player.sleepTimer.state) }
    }

    @Config(qualifiers = "w870dp-h657dp-xhdpi")
    @Test fun innerQueueSleepTimerSharesTheSameActiveState() {
        val graph=show { it.player.mockClock=false;it.settings.playerSide.value=PlayerSide.NONE }
        openPlayer()
        toggleQueue()
        compose.onNodeWithTag("queue-sleep-timer").assertIsDisplayed().performClick()
        compose.onNodeWithTag("sleep-track-end").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("sleep-timer-sheet-content").captureRoboImage("build/screenshots/phase2_6_sleep_inner.png")
        compose.onNodeWithTag("sleep-timer-start").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(SleepTimerState.TrackEnd,graph.player.sleepTimer.state) }
        compose.onNodeWithTag("player-sleep-timer").assertIsDisplayed().performClick()
        compose.onNodeWithTag("sleep-timer-status").assertIsDisplayed()
        compose.onNodeWithTag("sleep-timer-cancel").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(SleepTimerState.Off,graph.player.sleepTimer.state) }
    }

    // Compact

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactShelfFadesAboveTheCard() {
        show()
        shot("compact_fold_cover")
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val d = 3f
        fun lum(x: Int, y: Int): Int {
            val p = bmp.getPixel(x, y)
            return android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p)
        }
        fun cardRow(y: Int): Boolean {
            var n = 0
            var hit = 0
            var x = 48
            while (x < bmp.width - 48) {
                val p = bmp.getPixel(x, y)
                val r = android.graphics.Color.red(p)
                val g = android.graphics.Color.green(p)
                val b = android.graphics.Color.blue(p)
                if (b > 150 && b > r + 40 && b > g + 40) hit++
                n++
                x += 20
            }
            return n > 0 && hit * 2 > n
        }
        var y = bmp.height - 1
        while (y > bmp.height / 2 && !cardRow(y)) y--
        val cardBottom = y
        while (y > bmp.height / 2 && cardRow(y)) y--
        val cardTop = y + 1
        assertTrue("card is on screen ($cardTop..$cardBottom)", cardBottom - cardTop > 40)
        val above = (cardTop - 8 * d).toInt()
        val mid = (cardTop - 40 * d).toInt()
        val clear = (cardTop - 100 * d).toInt()
        var x = 24
        var best = 0
        var bestX = 24
        while (x < bmp.width - 24) {
            val v = lum(x, clear)
            if (v > best) { best = v; bestX = x }
            x += 12
        }
        val far = lum(bestX, clear)
        val middle = lum(bestX, mid)
        val close = lum(bestX, above)
        assertTrue("shelf is still bright 100dp above the card ($far at x=$bestX)", far > 200)
        assertTrue("fade has started 40dp above the card ($middle vs $far)", middle < far)
        assertTrue("shelf is near the page color 8dp above the card ($close vs $far)", close < far / 2)
    }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactMiniSwipeChangesSong() {
        val graph = show()
        val start = graph.player.currentTrack!!.id
        val card = { compose.onNodeWithContentDescription("플레이어 열기", substring = true) }
        card().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val next = graph.player.currentTrack!!.id
        assert(next != start)
        card().assertIsDisplayed()
        graph.player.seek(0.0)
        card().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(start, graph.player.currentTrack!!.id)
        card().assertIsDisplayed()
    }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactHome() { show(); shot("compact_home") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactHomeDark() { show(dark = true); shot("compact_home_dark") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactRelease() { show(); tap("Between Stations"); shot("compact_release") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactPlaylist() { show(); tap("나만의 믹스 1"); shot("compact_playlist") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactArtist() {
        show()
        compose.onNodeWithTag("nav-tab-LIBRARY").performClick()
        val root = compose.onNodeWithTag("library-root-list").assertIsDisplayed()
        // A lazy item can be composed inside bottom content padding while its
        // touch point is obscured by the floating mini-player. Scroll it to the
        // start using its stable key, then require the real destination.
        root.performScrollToKey("library.category.ARTISTS")
        compose.onNodeWithTag("library-category-ARTISTS").assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithTag("library-category-page-ARTISTS").assertIsDisplayed()
        val artists = compose.onNodeWithTag("library-items-ARTISTS").assertIsDisplayed()
        artists.performScrollToKey("artist.glass-orchard")
        compose.onNodeWithTag("library-item-artist.glass-orchard").assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithTag("artist-page-glass-orchard").assertIsDisplayed()
        compose.onNodeWithContentDescription("Glass Orchard 라디오 재생").assertIsDisplayed()
        compose.onNodeWithTag("player-menu-sheet").assertDoesNotExist()
        shot("compact_artist")
    }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactLibrary() { show(); tap("보관함"); shot("compact_library") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactLibraryAlbums() { show(); tap("보관함"); tap("앨범"); shot("compact_library_albums") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactSearch() {
        show(); tap("검색")
        compose.onNodeWithText("노래, 아티스트, 앨범 검색").performTextInput("Blue")
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        shot("compact_search")
    }

    // The mini player partway through a song: text and icons switch color at the fill's edge.
    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactMiniProgress() { show().player.seek(110.0); compose.waitForIdle(); shot("compact_mini_progress") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactMiniProgressDark() { show(dark = true).player.seek(110.0); compose.waitForIdle(); shot("compact_mini_progress_dark") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactPlayer() { show(); openPlayer(); shot("compact_player") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactPlayerDark() { show(dark = true); openPlayer(); shot("compact_player_dark") }

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun fullPlayerDoesNotApplyAnAdditionalHiddenBrightnessLimit() {
        val graph=show {
            it.player.mockClock=false
            it.settings.resetAmbient()
            it.settings.playerSide.value=PlayerSide.NONE
            it.settings.setAmbient(AmbientOption.ALBUM_OPACITY,100f)
            it.settings.setAmbient(AmbientOption.ALBUM_SPEED,0f)
            it.settings.setAmbient(AmbientOption.ALBUM_WARP,0f)
            it.settings.setAmbient(AmbientOption.ALBUM_DITHER,0f)
        }
        try {
            compose.runOnIdle {
                graph.player.play(Fixtures.tracks[12],Fixtures.tracks,QueueSource.Page("Afterimage"))
            }
            openPlayer()
            compose.waitUntil(timeoutMillis=10_000) {
                compose.onAllNodes(hasTestTag("player-ambient-ready"),useUnmergedTree=true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val backdrop=compose.onNodeWithTag("player-ambient-ready",useUnmergedTree=true).assertIsDisplayed()
            fun sample(): Float {
                val bitmap=backdrop.captureToImage().asAndroidBitmap()
                // Blank margin, outside art, transport, status icons and foreground text.
                return Color(bitmap.getPixel((bitmap.width*.025f).toInt(),(bitmap.height*.48f).toInt())).luminance()
            }
            val unrestricted=sample()
            assertTrue("actual player background is bright: "+unrestricted,unrestricted>.20f)
            shot("phase2_ambient_player_unrestricted")
            compose.runOnIdle { graph.settings.setAmbient(AmbientOption.ALBUM_PROTECT_TEXT,1f) }
            val protected=sample()
            assertTrue("opt-in protection: "+protected,protected<=.046f)
            shot("phase2_ambient_player_protected")
            compose.runOnIdle { graph.settings.setAmbient(AmbientOption.ALBUM_PROTECT_TEXT,0f) }
            assertEquals(unrestricted,sample(),.01f)
        } finally {
            compose.runOnIdle { graph.settings.resetAmbient() }
        }
    }

    // Fold 8's agreed widths; heights follow the supplied cover/inner mockup proportions.
    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun foldCoverPlayer() { show(); openPlayer(); shot("phase2_1_cover") }

    @Config(qualifiers = "w522dp-h463dp-xhdpi")
    @Test fun foldInnerPlayer() {
        show(configure = { it.settings.playerSide.value = dev.ema.musicprototype.app.PlayerSide.NONE })
        openPlayer()
        shot("phase2_1_inner")
    }

    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun playerSwitchFollowsActualMediaAndAvailability() {
        val graph = show()
        openPlayer()
        compose.onNodeWithContentDescription("노래").assertIsSelected().assertIsNotEnabled()
        compose.onNodeWithContentDescription("동영상").assertIsNotEnabled()
        shot("phase2_1_switch_disabled")
        compose.runOnIdle {
            graph.player.play(Fixtures.tracks[0], Fixtures.tracks.take(6), QueueSource.Page("Midnight Mail"))
        }
        compose.waitUntil(5_000) { graph.player.canSwitchMedia }
        compose.onNodeWithContentDescription("노래").assertIsSelected().assertIsEnabled()
        compose.onNodeWithContentDescription("동영상").assertIsEnabled()
        shot("phase2_1_switch_song")
        compose.onNodeWithContentDescription("동영상").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("동영상").assertIsSelected()
        shot("phase2_1_switch_video")
        compose.runOnIdle {
            graph.player.restore(SavedQueue(
                listOf(QueueItem("video-only", QueueVariant(Fixtures.tracks[0], MediaKind.USER_VIDEO))),
                0, 0.0, true, null,
            ))
        }
        compose.onNodeWithContentDescription("동영상").assertIsSelected().assertIsNotEnabled()
        compose.onNodeWithContentDescription("노래").assertIsNotEnabled()
        shot("phase2_1_switch_video_only")
    }

    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun queueHeaderUsesItsSource() {
        show()
        openPlayer()
        val queue = compose.onNodeWithContentDescription("다음 트랙").assertIsDisplayed()
        val timer = compose.onNodeWithTag("player-sleep-timer").assertIsDisplayed()
        val actions = compose.onNodeWithTag("player-actions").fetchSemanticsNode().boundsInRoot
        assertEquals(actions.center.x, timer.fetchSemanticsNode().boundsInRoot.center.x, 1f)
        queue.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Midnight Mail"))
        queue.performClick()
        compose.onNodeWithText("재생 중인 곳").assertIsDisplayed()
        shot("phase2_1_queue_source")
        compose.onNodeWithText("재생 중인 곳").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("플레이어 열기", substring = true).assertIsDisplayed()
    }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun playerTitlePausesAtEachLapAndMovesBetweenPauses() {
        val title = "Midnight Window – long version"
        var cycleMs = 0L
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MusicTheme {
                val width = 150.dp
                val measured = rememberTextMeasurer().measure(AnnotatedString(title), AppType.titleL, softWrap = false, maxLines = 1)
                cycleMs = with(LocalDensity.current) {
                    val distance = measured.size.width + width.roundToPx() / 3
                    1_500L + (distance / 30.dp.toPx() * 1_000).roundToInt()
                }
                Surface { Box(Modifier.width(width)) { MarqueeTitle(title, AppType.titleL) } }
            }
        }
        compose.mainClock.advanceTimeBy(160)
        val node = compose.onNodeWithText(title)
        val first = node.captureToImage().asAndroidBitmap()
        val start = compose.mainClock.currentTime
        compose.mainClock.advanceTimeBy(500)
        assertTrue("The title must wait before moving", first.sameAs(node.captureToImage().asAndroidBitmap()))
        shot("phase2_1_marquee_rest")
        compose.mainClock.advanceTimeBy(2_000)
        assertTrue("The title must scroll rather than truncate", !first.sameAs(node.captureToImage().asAndroidBitmap()))
        shot("phase2_1_marquee_moving")
        compose.mainClock.advanceTimeBy(start + cycleMs + 500 - compose.mainClock.currentTime)
        assertTrue("The next lap must wait at the same starting position", first.sameAs(node.captureToImage().asAndroidBitmap()))
    }

    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun transportFollowsActualPlayerStateAndSeeksOnlyOnRelease() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true)
        val player = graph.player
        player.mockClock = false
        val first = Fixtures.tracks[3]
        val next = Fixtures.tracks[4]
        player.restore(SavedQueue(listOf(QueueItem.local(first), QueueItem.local(next)), 0, 0.0, false, QueueSource.Page("앨범")))
        compose.setContent {
            MusicTheme {
                Surface {
                    Column(Modifier.width(395.dp)) {
                        Position(player, graph.settings.showRemainingTime)
                        Transport(player)
                    }
                }
            }
        }
        val bar = compose.onNodeWithContentDescription("재생 위치")
        val shuffle = compose.onNodeWithContentDescription("임의 재생")
        val repeat = compose.onNodeWithContentDescription("반복")
        val previous = compose.onNodeWithContentDescription("이전 곡")
        val forward = compose.onNodeWithContentDescription("다음 곡")
        previous.assertWidthIsEqualTo(Size.transportSkipTouch)
        forward.assertWidthIsEqualTo(Size.transportSkipTouch)
        compose.onNodeWithContentDescription("재생").assertWidthIsEqualTo(Size.play).performClick()
        compose.runOnIdle { assertTrue(player.isPlaying) }
        compose.onNodeWithContentDescription("일시정지").performClick()
        compose.runOnIdle { assertTrue(!player.isPlaying) }
        shuffle.assertIsOff().performClick()
        shuffle.assertIsOn().performClick()
        shuffle.assertIsOff()
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "해제")).performClick()
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "전체 반복"))
        shot("phase2_2_repeat_all")
        repeat.performClick()
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "한 곡 반복"))
        shot("phase2_2_repeat_one")
        repeat.performClick()
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "해제"))

        bar.performTouchInput { down(center) }
        compose.runOnIdle { assertEquals(0.0, player.position, 0.001) }
        shot("phase2_2_seek_held")
        bar.performTouchInput { up() }
        compose.runOnIdle { assertEquals(first.duration!! / 2, player.position, 1.0) }
        previous.performClick()
        compose.runOnIdle { assertEquals(0.0, player.position, 0.001) }

        // A change of entry while dragging cancels the old preview.
        bar.performTouchInput { down(center) }
        compose.runOnIdle { player.next() }
        bar.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(next.id, player.currentTrack?.id)
            assertEquals(0.0, player.position, 0.001)
        }
        forward.assertIsNotEnabled()
        bar.performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(next.duration!! / 2, player.position, 1.0) }
        bar.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0.25f)) }
        compose.runOnIdle { assertEquals(next.duration!! / 4, player.position, 1.0) }
        shot("phase2_2_transport")
    }

    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun tappingRightTimeSwitchesDisplayAndKeepsTheChoiceForTheNextTrack() {
        val graph = AppGraph(ApplicationProvider.getApplicationContext(), useFixtures = true)
        val player = graph.player
        val first = Fixtures.tracks[3]
        val next = Fixtures.tracks[4]
        val setting = graph.settings.showRemainingTime
        setting.value = false
        player.mockClock = false
        player.restore(SavedQueue(listOf(QueueItem.local(first), QueueItem.local(next)), 0, 72.0, false, null))
        compose.setContent {
            MusicTheme { Surface { Column(Modifier.width(395.dp)) { Position(player, setting) } } }
        }
        try {
            compose.onNodeWithText("1:12").assertIsDisplayed()
            compose.onNodeWithText("3:58").performClick()
            compose.onNodeWithText("-2:46").assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(72.0, player.position, 0.001)
                assertTrue(AppSettings(ApplicationProvider.getApplicationContext()).showRemainingTime.value)
            }
            shot("phase2_2_time_remaining")
            compose.onNodeWithContentDescription("재생 위치").performTouchInput { down(center) }
            compose.onNodeWithText("-1:59").assertIsDisplayed()
            compose.runOnIdle { assertEquals(72.0, player.position, 0.001) }
            compose.onNodeWithContentDescription("재생 위치").performTouchInput { up() }
            compose.runOnIdle { player.seek(first.duration!!) }
            compose.onNodeWithText("-0:00").assertIsDisplayed()
            compose.runOnIdle { player.next() }
            compose.onNodeWithText("-3:17").performClick()
            compose.onNodeWithText("3:17").assertIsDisplayed()
            compose.runOnIdle { assertTrue(!setting.value) }
            shot("phase2_2_time_total")
            compose.runOnIdle {
                player.restore(SavedQueue(listOf(QueueItem.local(next.copy(duration = null))), 0, 0.0, false, null))
            }
            compose.onNodeWithText("--:--").assertIsNotEnabled()
        } finally {
            compose.runOnIdle { setting.value = false }
        }
    }

    @Config(qualifiers = "w443dp-h984dp-xxhdpi")
    @Test fun foldCoverTransport() {
        val graph = show(configure = { it.player.mockClock = false })
        openPlayer()
        compose.runOnIdle { graph.player.seek(42.0) }
        shot("phase2_2_cover")
    }

    @Config(qualifiers = "w522dp-h463dp-xhdpi")
    @Test fun foldInnerTransport() {
        val graph = show(configure = {
            it.player.mockClock = false
            it.settings.playerSide.value = dev.ema.musicprototype.app.PlayerSide.NONE
        })
        openPlayer()
        compose.runOnIdle { graph.player.seek(42.0) }
        shot("phase2_2_inner")
    }

    @Config(qualifiers = "w444dp-h701dp-450dpi")
    @Test fun measuredCoverKeepsTransportWhileShowingTheQueue() {
        val graph = show(playing = false, fixtureLyrics = playerLyrics()) { it.player.mockClock = false }
        val source = QueueSource.Page("심야의 우편함", Route.ReleasePage("midnight-mail"))
        val track = Fixtures.tracks[3]
        val next = Fixtures.tracks[4].copy(title = "새벽에 온 편지")
        val following = Fixtures.tracks[5].copy(title = "다음 날 아침")
        compose.runOnIdle { graph.player.play(track, listOf(track, next, following), source) }
        compose.waitForIdle()
        openPlayer()
        assertTransportFits()
        shot("phase2_3_cover_player")

        toggleQueue()
        assertQueueSourceAligned(source.title, next.title)
        compose.onNodeWithText("재생 중인 곳").assert(hasClickAction())
        assertTransportFits()
        shot("phase2_3_cover_queue")

        tap(next.title)
        compose.runOnIdle { assertEquals(next.id, graph.player.currentTrack?.id) }
        compose.onNodeWithText(following.title).assertIsDisplayed()
        toggleQueue()
        compose.onNodeWithText("재생 중인 곳").assertDoesNotExist()
        compose.onNodeWithContentDescription("가사").performClick()
        compose.onNodeWithText(PLAYER_LYRIC).assertIsDisplayed()
        shot("phase2_3_cover_lyrics")
    }

    @Config(qualifiers = "w444dp-h701dp-450dpi")
    @Test fun queueShowsCurrentAndKnownRecommendationSectionsWithSharedControls() {
        val graph = show(playing = false) { it.player.mockClock = false }
        val tracks = Fixtures.tracks.take(3)
        val items = tracks.mapIndexed { i, track -> QueueItem.local(track, "section-$i") }
        compose.runOnIdle {
            graph.player.restore(SavedQueue(items, 0, 0.0, false, QueueSource.Page("Queue sections"), repeatScopeSize = 2))
        }
        openPlayer()
        toggleQueue()
        compose.onNodeWithTag("queue-current-row").assertIsDisplayed().assert(!hasClickAction())
        compose.onNodeWithText("지금 재생 중").assertIsDisplayed()
        compose.onNodeWithText("다음 곡").assertIsDisplayed()
        shot("phase2_5_cover_queue")
        val list = compose.onNodeWithTag("player-queue-list")
        list.performScrollToNode(hasText(tracks[2].title))
        compose.onNodeWithText("자동 추천").assertIsDisplayed()
        compose.onNodeWithText(tracks[2].title).assertIsDisplayed()
        compose.onNodeWithContentDescription("대기열 반복").performClick()
        compose.onNodeWithContentDescription("반복").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "전체 반복"))
        compose.onNodeWithText("자동 추천").assertDoesNotExist()
        compose.onNodeWithContentDescription("대기열 임의 재생").performClick().assertIsOn()
        compose.onNodeWithContentDescription("임의 재생").assertIsOn()
        compose.runOnIdle { assertEquals(tracks[0].id, graph.player.currentTrack?.id) }
    }

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun measuredInnerPlacesArtLeftAndRemembersTheOpenPane() {
        val graph = show(fixtureLyrics = playerLyrics()) {
            it.player.mockClock = false
            it.settings.playerSide.value = PlayerSide.NONE
        }
        openPlayer()
        val controls = assertTransportFits()
        val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val media = compose.onNodeWithTag("player-media").assertIsDisplayed().fetchSemanticsNode()
        val metadata = compose.onNodeWithTag("player-metadata").assertIsDisplayed().fetchSemanticsNode()
        // SemanticsNode retains layout coordinates, which can change after the pane animates.
        val mediaBounds = media.boundsInRoot
        assertTrue(mediaBounds.right <= viewport.center.x)
        assertTrue(metadata.boundsInRoot.left >= viewport.center.x)
        assertTrue(controls.first().left >= viewport.center.x)
        val mediaNodeId = media.id
        shot("phase2_3_inner_solo")

        toggleQueue()
        assertWidePaneSelected(PlayerSide.QUEUE)
        assertWidePanelHeaderFits()
        assertTransportFits()
        val movedMedia = compose.onNodeWithTag("player-media").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(mediaNodeId, movedMedia.id)
        assertTrue(movedMedia.boundsInRoot.left >= viewport.center.x)
        val movedBounds = movedMedia.boundsInRoot
        assertTrue("Art should shrink when opening a pane: ${mediaBounds.width} -> ${movedBounds.width}", movedBounds.width < mediaBounds.width)
        assertTrue(compose.onNodeWithTag("player-queue-list").fetchSemanticsNode().boundsInRoot.right <= viewport.center.x)
        shot("phase2_3_inner_queue")
        compose.onNodeWithContentDescription("플레이어 접기").performClick()
        compose.waitForIdle()
        openPlayer()
        assertWidePaneSelected(PlayerSide.QUEUE)
        compose.runOnIdle { assertEquals(PlayerSide.QUEUE, graph.settings.playerSide.value) }

        repeat(2) {
            compose.onNodeWithText("가사").performTouchInput { click() }
            assertWidePaneSelected(PlayerSide.LYRICS)
        }
        compose.runOnIdle { assertEquals(PlayerSide.LYRICS, graph.settings.playerSide.value) }
        assertTransportFits()
        shot("phase2_3_inner_lyrics")

        repeat(2) {
            compose.onNodeWithText("대기열").performTouchInput { click() }
            assertWidePaneSelected(PlayerSide.QUEUE)
        }
        compose.runOnIdle { assertEquals(PlayerSide.QUEUE, graph.settings.playerSide.value) }
        val lowerLyrics = compose.onNodeWithContentDescription("가사")
        lowerLyrics.assertIsDisplayed().performTouchInput { click() }.assertIsSelected()
        assertWidePaneSelected(PlayerSide.LYRICS)
        lowerLyrics.performTouchInput { click() }.assertIsNotSelected()
        assertWidePaneClosed(graph)
        lowerLyrics.performTouchInput { click() }.assertIsSelected()
        assertWidePaneSelected(PlayerSide.LYRICS)

        val lowerQueue = compose.onNodeWithContentDescription("다음 트랙")
        lowerQueue.assertIsDisplayed().performTouchInput { click() }.assertIsSelected()
        assertWidePaneSelected(PlayerSide.QUEUE)
        lowerQueue.performTouchInput { click() }.assertIsNotSelected()
        assertWidePaneClosed(graph)
        assertTransportFits()
    }

    @Config(qualifiers = "w522dp-h463dp-xhdpi")
    @Test fun narrowTwoPaneQueueKeepsFullTransportTargetsAndAccessibleSource() {
        val graph = show(playing = false, fixtureLyrics = playerLyrics()) {
            it.player.mockClock = false
            it.settings.playerSide.value = PlayerSide.NONE
        }
        val track = Fixtures.tracks[3]
        val next = Fixtures.tracks[4].copy(title = "새벽에 온 편지")
        val longSource = "밤을 지나 도착한 편지 · 두 번째 공연 실황과 오래 기다린 미공개 트랙 모음"
        compose.runOnIdle { graph.player.play(track, listOf(track, next), QueueSource.Page(longSource)) }
        compose.waitForIdle()
        openPlayer()
        toggleQueue()
        assertWidePaneSelected(PlayerSide.QUEUE)
        assertWidePanelHeaderFits(narrow = true)
        // The current row now precedes the upcoming rows. A short pane scrolls
        // instead of removing the current row or shrinking playback controls.
        compose.onNodeWithTag("queue-current-row").assertIsDisplayed()
        compose.onNodeWithTag("player-queue-list").performScrollToNode(hasText(next.title))
        assertQueueSourceAligned(longSource, next.title)
        compose.onNodeWithText("재생 중인 곳").assert(!hasClickAction())
        compose.onNodeWithText(longSource, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(getLayout(layouts))
                assertTrue(layouts.single().isLineEllipsized(0))
            }
        val heading = compose.onNodeWithText("재생 중인 곳").fetchSemanticsNode().boundsInRoot
        val controls = assertTransportFits()
        val center = compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x
        assertTrue(heading.left < center)
        assertTrue(controls.first().left < center && controls.last().right > center)
        val firstRow = compose.onNodeWithText(next.title).fetchSemanticsNode().boundsInRoot
        val rowHeight = controls.first().height * (Size.row.value / Size.touch.value)
        assertTrue("The whole first queue row must be visible", firstRow.height >= rowHeight - 1f)
        shot("phase2_3_narrow_queue")

        repeat(2) {
            compose.onNodeWithText("가사").performTouchInput { click() }
            assertWidePaneSelected(PlayerSide.LYRICS)
        }
        assertTransportFits()
        repeat(2) {
            compose.onNodeWithText("대기열").performTouchInput { click() }
            assertWidePaneSelected(PlayerSide.QUEUE)
        }
        compose.runOnIdle {
            graph.player.restore(SavedQueue(listOf(track, next).map { QueueItem.local(it) }, 0, 0.0, false, null))
        }
        compose.onNodeWithText("출처 정보 없음").assertIsDisplayed().assert(!hasClickAction())
        compose.onNodeWithContentDescription("왼쪽 패널 닫기").assertIsDisplayed().performTouchInput { click() }
        assertWidePaneClosed(graph)
    }

    private fun assertWidePaneClosed(graph: AppGraph) {
        compose.onNodeWithText("재생 중인 곳").assertDoesNotExist()
        compose.onNodeWithText(PLAYER_LYRIC).assertDoesNotExist()
        compose.onNodeWithContentDescription("왼쪽 패널 닫기").assertDoesNotExist()
        compose.runOnIdle { assertEquals(PlayerSide.NONE, graph.settings.playerSide.value) }
    }

    private fun assertWidePaneSelected(side: PlayerSide) {
        val lyricsSelected = side == PlayerSide.LYRICS
        compose.onNodeWithText("가사").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, lyricsSelected))
        compose.onNodeWithText("대기열").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, !lyricsSelected))
        val visible = if (lyricsSelected) PLAYER_LYRIC else "재생 중인 곳"
        val hidden = if (lyricsSelected) "재생 중인 곳" else PLAYER_LYRIC
        compose.onNodeWithText(visible).assertIsDisplayed()
        compose.onNodeWithText(hidden).assertDoesNotExist()
    }

    private fun assertWidePanelHeaderFits(narrow: Boolean = false) {
        val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val lyrics = compose.onNodeWithText("가사").assertIsDisplayed().fetchSemanticsNode()
        val queue = compose.onNodeWithText("대기열").assertIsDisplayed().fetchSemanticsNode()
        val closeAction = compose.onNodeWithContentDescription("왼쪽 패널 닫기")
        val close = if (narrow) closeAction.assertIsDisplayed()
            .assertWidthIsEqualTo(Size.touch).assertHeightIsEqualTo(Size.touch).fetchSemanticsNode()
        else { closeAction.assertDoesNotExist(); null }
        for (node in listOfNotNull(lyrics, queue, close)) {
            val bounds = node.boundsInRoot
            assertEquals(node.size.width.toFloat(), bounds.width, 1f)
            assertEquals(node.size.height.toFloat(), bounds.height, 1f)
            assertTrue(bounds.left >= viewport.left && bounds.right <= viewport.center.x)
            assertTrue(bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
            assertEquals(lyrics.boundsInRoot.center.y, bounds.center.y, 1f)
        }
        assertTrue(lyrics.boundsInRoot.right <= queue.boundsInRoot.left)
        if (close != null) assertTrue(queue.boundsInRoot.right <= close.boundsInRoot.left)
    }

    private fun toggleQueue() {
        compose.onNodeWithContentDescription("다음 트랙").performClick()
        compose.waitForIdle()
    }

    private fun assertQueueSourceAligned(source: String, firstRow: String) {
        val label = compose.onNodeWithText("재생 중인 곳", useUnmergedTree = true).assertIsDisplayed()
        val name = compose.onNodeWithText(source, useUnmergedTree = true).assertIsDisplayed()
        // The clickable row now spans its full container; compare actual content
        // rather than incorrectly treating the outer hit rectangle as artwork.
        val title = compose.onNodeWithText(firstRow, useUnmergedTree = true).assertIsDisplayed()
        val artAndGap = with(compose.density) { (Size.rowArt + Space.m).toPx() }
        val rowContentStart = title.fetchSemanticsNode().boundsInRoot.left - artAndGap
        assertEquals(rowContentStart, label.fetchSemanticsNode().boundsInRoot.left, 2f)
        assertEquals(rowContentStart, name.fetchSemanticsNode().boundsInRoot.left, 2f)
    }

    private fun assertTransportFits(): List<Rect> {
        val labels = listOf("임의 재생", "이전 곡", "일시정지", "다음 곡", "반복")
        val sizes = listOf(Size.touch, Size.transportSkipTouch, Size.play, Size.transportSkipTouch, Size.touch)
        val controls = labels.zip(sizes).map { (label, size) ->
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
                .assertWidthIsEqualTo(size).assertHeightIsEqualTo(size).fetchSemanticsNode().boundsInRoot
        }
        for ((previous, next) in controls.zipWithNext()) {
            assertTrue(previous.right <= next.left)
            assertTrue(abs(previous.center.y - next.center.y) <= 1f)
        }
        return controls
    }

    private fun playerLyrics() = LyricsFinder(
        emptyList(), LyricsSource { Lyrics.plain("$PLAYER_LYRIC\n아침을 기다려", "Fixtures") },
    )

    @Config(qualifiers = "w444dp-h701dp-450dpi")
    @Test fun accountMenuUsesFullWidthActionRowsAndBodyTypography() {
        show()
        openSheet()
        val sheet = compose.onNodeWithTag("app-sheet").assertIsDisplayed()
        val row = compose.onNodeWithText("설정").assertIsDisplayed()
        row.assertHeightIsEqualTo(Size.accountAction)
        val sheetBounds = sheet.fetchSemanticsNode().boundsInRoot
        val rowBounds = row.fetchSemanticsNode().boundsInRoot
        assertEquals(sheetBounds.left, rowBounds.left, 1f)
        assertEquals(sheetBounds.right, rowBounds.right, 1f)
        val label = compose.onNodeWithText("설정", useUnmergedTree = true)
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { get ->
            val results = mutableListOf<TextLayoutResult>()
            assertTrue(get(results))
            assertEquals(AppType.body.fontSize, results.single().layoutInput.style.fontSize)
            assertEquals(FontWeight.Normal, results.single().layoutInput.style.fontWeight)
        }
        sheet.captureRoboImage("build/screenshots/phase2_5_account_consistent_cover.png")
        // A tap inside the left 24dp gutter is still a tap on the same row.
        row.performTouchInput { click(Offset(4.dp.toPx(), center.y)) }
        compose.onNodeWithTag("app-sheet").assertDoesNotExist()
        compose.onNodeWithContentDescription("설정 검색").assertIsDisplayed()
    }

    @Config(qualifiers = "w444dp-h701dp-450dpi")
    @Test fun songOptionsUsesCommonActionSheet() = verifyCatalogSongSheet(wide = false)

    @Config(qualifiers = "w870dp-h657dp-450dpi")
    @Test fun wideSongOptionsUsesCommonActionSheet() = verifyCatalogSongSheet(wide = true)

    private fun verifyCatalogSongSheet(wide: Boolean) {
        val graph = show { it.player.mockClock = false }
        val track = checkNotNull(Fixtures.track("two-stations"))
        val original = graph.player.currentItem?.id
        val initialCount = graph.player.upcoming.count { it.track.id == track.id }
        tap("Between Stations")
        // Scroll past the large album header so the exact row is visible and not under
        // the mini-player/tab chrome. Never click the first generic options match.
        compose.onNodeWithTag("release-track-list").performScrollToIndex(1)
        val options = compose.onNodeWithContentDescription("${track.title} 옵션").assertIsDisplayed()
        options.performTouchInput { click() }
        val sheet = compose.onNodeWithTag("song-menu-sheet").assertIsDisplayed()
        if (wide) sheet.assertWidthIsEqualTo(440.dp)
        val action = compose.onNodeWithText("다음에 재생").assertIsDisplayed().assertIsEnabled()
        action.assertHeightIsEqualTo(Size.touch)
        val bounds = sheet.fetchSemanticsNode().boundsInRoot
        val row = action.fetchSemanticsNode().boundsInRoot
        assertEquals(bounds.left, row.left, 1f)
        assertEquals(bounds.right, row.right, 1f)
        compose.onNode(hasText(track.title) and hasAnyAncestor(hasTestTag("song-menu-sheet")), useUnmergedTree = true).assertIsDisplayed()
        sheet.captureRoboImage("build/screenshots/phase2_5_song_menu_consistent_${if (wide) "inner" else "cover"}.png")
        action.performClick()
        sheet.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(original, graph.player.currentItem?.id)
            assertEquals(initialCount + 1, graph.player.upcoming.count { it.track.id == track.id })
            assertEquals(track.id, graph.player.upcoming.first().track.id)
        }

        // A real long press opens that same sheet without starting the catalog track.
        compose.onNodeWithText(track.title).assertIsDisplayed().performTouchInput { longClick() }
        sheet.assertIsDisplayed()
        compose.runOnIdle { assertEquals(original, graph.player.currentItem?.id) }
    }

    // 설정 and the pages under it.
    private fun openSheet() { compose.onNodeWithContentDescription("계정과 설정").performClick(); compose.waitForIdle() }
    private fun openSettings() { openSheet(); tap("설정") }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactAccountSheet() { show(); openSheet(); shot("compact_account_sheet") }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactSettings() { show(); openSettings(); shot("compact_settings") }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactSettingsLyrics() { show(); openSettings(); tap("가사"); shot("compact_settings_lyrics") }

    /** The real document contract still creates/parses the intent; only the external file
     * picker is replaced. Return a selected file URI to the actual UI callback. */
    private class AmbientDocumentPicker(private val context: Context): ActivityResultRegistryOwner {
        var requestCode: Int?=null
        var intent: Intent?=null
        override val activityResultRegistry=object: ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode: Int,contract: ActivityResultContract<I,O>,
                input: I,options: ActivityOptionsCompat?) {
                this@AmbientDocumentPicker.requestCode=requestCode
                intent=contract.createIntent(context,input)
            }
        }
        fun deliver(uri: Uri?) {
            assertTrue(activityResultRegistry.dispatchResult(requireNotNull(requestCode),
                if(uri==null) Activity.RESULT_CANCELED else Activity.RESULT_OK,
                uri?.let { Intent().setData(it) }))
        }
    }

    private fun selectSettingsCategory(category: SettingsCategory) {
        compose.onNodeWithTag("settings-categories").assertIsDisplayed().performScrollToKey(category.name)
        compose.onNodeWithTag("settings-category-${category.name}").assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithTag("settings-detail-${category.name}").assertIsDisplayed()
    }

    private fun showAmbientPreview(video: Boolean) {
        val list=compose.onNodeWithTag("settings-detail-AMBIENT").assertIsDisplayed()
        list.performScrollToKey("ambient-preview")
        val chip=compose.onNodeWithTag(if(video) "ambient-preview-video" else "ambient-preview-album")
        chip.assertIsDisplayed().performTouchInput { click() }.assertIsSelected()
        compose.waitUntil(timeoutMillis=10_000) {
            compose.onAllNodes(hasTestTag("ambient-preview-ready"),useUnmergedTree=true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("ambient-settings-preview").assertIsDisplayed()
        compose.onNodeWithTag("ambient-preview-ready",useUnmergedTree=true).assertIsDisplayed()
    }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactAmbientSettingsExposePreviewAndExport() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val picker=AmbientDocumentPicker(context)
        val graph=show(resultOwner=picker) {
            it.settings.resetAmbient()
            it.settings.settingsCategory.value=SettingsCategory.PLAYBACK
            it.player.mockClock=false
        }
        openSettings()
        selectSettingsCategory(SettingsCategory.AMBIENT)
        showAmbientPreview(false)
        showAmbientPreview(true)
        shot("phase2_ambient_settings")
        val list=compose.onNodeWithTag("settings-detail-AMBIENT")
        list.performScrollToKey("ambient-ALBUM_BLUR")
        // Exercise the actual slider semantics instead of calling the settings model directly.
        val slider=compose.onNode(hasAnyAncestor(hasTestTag("ambient-ALBUM_BLUR")) and
            SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.assertIsDisplayed().performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(17f)) }
        compose.runOnIdle {
            val saved=AppSettings(context).ambientTuning
            assertEquals(17f,graph.settings.ambientTuning[AmbientOption.ALBUM_BLUR],.001f)
            assertEquals(17f,saved[AmbientOption.ALBUM_BLUR],.001f)
        }
        shot("phase2_ambient_settings_values")
        list.performScrollToKey("ambient-files")
        val export=compose.onNodeWithTag("ambient-export")
        export.assertIsDisplayed().performTouchInput { click() }.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(Intent.ACTION_CREATE_DOCUMENT,picker.intent?.action)
            assertEquals("application/json",picker.intent?.type)
            assertEquals("candy-ambient.json",picker.intent?.getStringExtra(Intent.EXTRA_TITLE))
        }
        // Recycle the export row before returning the document result. The page, not
        // the row, owns the callback and the exact preset captured when it was opened.
        list.performScrollToKey("ambient-RENDER_FPS")
        compose.runOnIdle { graph.settings.setAmbient(AmbientOption.ALBUM_BLUR,23f) }
        val file=File.createTempFile("candy-ambient-",".json",context.cacheDir)
        try {
            compose.runOnIdle { picker.deliver(Uri.fromFile(file)) }
            compose.waitUntil(timeoutMillis=10_000) {
                compose.onAllNodesWithText("앰비언트 설정 파일을 저장했어요.").fetchSemanticsNodes().isNotEmpty()
            }
            val json=Json.parse(file.readText())
            assertEquals("candy.ambient.settings",json["format"]?.string)
            assertEquals(1.0,json["version"]?.number)
            assertEquals(17.0,json["album"]?.get("blurPasses")?.number)
            assertEquals(setOf("format","version","enabled","album","video","halo","audio","performance"),
                (json as Json.Obj).fields.keys)
            compose.onNodeWithText("확인").performClick()
            list.performScrollToKey("ambient-files")
            export.assertIsDisplayed().assertIsEnabled().performClick()
            compose.runOnIdle { picker.deliver(null) }
            export.assertIsEnabled()
        } finally {
            file.delete()
            compose.runOnIdle { graph.settings.resetAmbient() }
        }
    }

    @Config(qualifiers = "w870dp-h657dp-xhdpi")
    @Test fun wideAmbientSettingsKeepsRailWorkingAndResetsDetailScroll() {
        show { it.settings.settingsCategory.value=SettingsCategory.PLAYBACK;it.player.mockClock=false }
        openSettings()
        selectSettingsCategory(SettingsCategory.DISPLAY)
        compose.onNodeWithTag("settings-display-ambient").assertIsDisplayed().performTouchInput { click() }
        showAmbientPreview(true)
        shot("phase2_ambient_settings_inner")
        compose.onNodeWithTag("settings-detail-AMBIENT").performScrollToKey("ambient-RENDER_FPS")
        selectSettingsCategory(SettingsCategory.PLAYBACK)
        selectSettingsCategory(SettingsCategory.AMBIENT)
        showAmbientPreview(false)
    }

    @Config(qualifiers = "w443dp-h700dp-xxhdpi")
    @Test fun compactSettingsSearch() {
        show(); openSettings()
        compose.onNodeWithContentDescription("설정 검색").performClick()
        compose.waitForIdle()
        shot("compact_settings_search")
    }

    @Config(qualifiers = "w522dp-h840dp-xhdpi")
    @Test fun wideSettings() { show(); openSettings(); shot("wide_settings") }

    @Config(qualifiers = "w400dp-h880dp-xxhdpi")
    @Test fun compactDeveloperFlags() { show(); openSettings(); tap("개발 플래그"); shot("compact_settings_dev") }

    // Medium (the unfolded Fold): one pane, the Now Playing strip.

    @Config(qualifiers = "w700dp-h780dp-xhdpi")
    @Test fun mediumHome() { show(); shot("medium_home") }

    @Config(qualifiers = "w700dp-h780dp-xhdpi")
    @Test fun mediumRelease() { show(); tap("Between Stations"); shot("medium_release") }

    // Expanded: the Now Playing strip, and the full frame player it opens (the player and 다음 트랙,
    // since sample data has no lyrics).

    @Config(qualifiers = "w1000dp-h780dp-xhdpi")
    @Test fun expandedStrip() { show(); shot("expanded_strip") }

    @Config(qualifiers = "w1000dp-h780dp-xhdpi")
    @Test fun expandedFullFrame() {
        show()
        openPlayer()
        shot("expanded_full_frame")
    }

    private companion object {
        const val PLAYER_LYRIC = "접힌 밤을 건너"
    }
}
