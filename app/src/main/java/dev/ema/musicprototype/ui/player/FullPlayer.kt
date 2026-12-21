@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.player

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import dev.ema.musicprototype.app.PlayerSide
import dev.ema.musicprototype.ui.components.AppChip
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.theme.AppColors
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.ui.AppSnackbarHost
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.label
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

private enum class Sheet { Open, Closed }

/** How far the player shrinks by the end of a predictive back gesture. */
private const val BACK_GESTURE_MIN_SCALE = 0.9f

/**
 * The full player, with an optional side panel on wide windows.
 */
@Composable
fun NowPlayingScreen(close: () -> Unit, modifier: Modifier = Modifier) {
    val player = LocalGraph.current.player
    if (player.currentTrack == null) return
    PlayerOverlay(player, close, modifier)
}

/**
 * Over the app in the same window, so its artwork can be shared with the mini player. It follows
 * the finger when dragged down and closes past the halfway point or on a fling; predictive back
 * shrinks it as the gesture goes.
 */
@Composable
private fun PlayerOverlay(player: PlayerModel, close: () -> Unit, modifier: Modifier) {
    var backProgress by remember { mutableFloatStateOf(0f) }
    val drag = remember { AnchoredDraggableState(Sheet.Open) }

    PredictiveBackHandler { events ->
        try {
            events.collect { backProgress = it.progress }
            close()
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        }
    }
    LaunchedEffect(drag) { snapshotFlow { drag.settledValue }.collect { if (it == Sheet.Closed) close() } }

    PlayerTheme {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = modifier.fillMaxSize()
                .onSizeChanged { drag.updateAnchors(DraggableAnchors { Sheet.Open at 0f; Sheet.Closed at it.height.toFloat() }) }
                .offset { IntOffset(0, drag.offset.takeIf { !it.isNaN() }?.roundToInt() ?: 0) }
                .graphicsLayer {
                    // Predictive back: the player steps back toward the card it came from.
                    val scale = 1f - backProgress * (1f - BACK_GESTURE_MIN_SCALE)
                    scaleX = scale; scaleY = scale
                    shape = RoundedCornerShape(Space.xxl * backProgress)
                    clip = backProgress > 0f
                }
                .anchoredDraggable(drag, Orientation.Vertical),
        ) {
            PlayerAmbient(player) {
                PlayerBody(player, close, Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
            }
        }
    }
}

@Composable
private fun PlayerBody(player: PlayerModel, collapse: () -> Unit, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val wide = LocalWindowLayout.current.fullFramePlayer
    val preference = graph.settings.playerSide
    var sessionSide by rememberSaveable { mutableStateOf<PlayerSide?>(null) }
    val side = sessionSide ?: if (wide) preference.value else PlayerSide.NONE
    val showCompactLyrics = graph.lyrics != null || side == PlayerSide.LYRICS
    val queueScroll = rememberLazyListState()
    val lyricsViewport = rememberLyricsViewportState(player)
    // Do not carry a menu or its action target across an automatic track/media change.
    var menuPage by remember(player.currentItem?.id, player.currentTrack?.id) { mutableStateOf<PlayerMenuPage?>(null) }
    val lyricSession = rememberPlayerLyricsSession(player, side == PlayerSide.LYRICS || menuPage == PlayerMenuPage.LYRICS)
    var timerOpen by rememberSaveable { mutableStateOf(false) }
    fun openTimer() { menuPage = null; timerOpen = true }
    val activeMenu = menuPage
    if (activeMenu == PlayerMenuPage.QUALITY && !player.playsVideo) SideEffect { menuPage = null }

    fun selectSide(selection: PlayerSide) {
        sessionSide = selection
        if (wide && preference.value != selection) preference.value = selection
    }
    // On unfolding, carry the compact choice into the wide player. An untouched compact
    // player has no session choice yet, so the last wide selection applies.
    LaunchedEffect(wide) {
        if (wide) selectSide(sessionSide ?: preference.value)
    }
    // Lower actions toggle the panel; the tabs inside it only select its content.
    fun toggleSide(selection: PlayerSide) {
        selectSide(if (side == selection) PlayerSide.NONE else selection)
    }
    BackHandler(enabled = !wide && side == PlayerSide.QUEUE) { selectSide(PlayerSide.NONE) }

    AdaptivePlayer(player, side, wide, queueScroll, lyricsViewport, lyricSession,
        ::selectSide, ::toggleSide, showCompactLyrics, collapse, { menuPage = PlayerMenuPage.ROOT }, ::openTimer, modifier)
    if(timerOpen) SleepTimerSheet(player, close = { timerOpen = false })
    else if (activeMenu != null && (activeMenu != PlayerMenuPage.QUALITY || player.playsVideo)) {
        PlayerMenuSheet(player, lyricSession, activeMenu, { menuPage = it }, { menuPage = null }, ::openTimer)
    }
}

/** Use the same three targets as the measured Fold8 frames. The queue header still
 * shows the source and links to it, and its name is announced on the queue action. */
@Composable
internal fun PlayerPanelActions(player: PlayerModel, side: PlayerSide, choose: (PlayerSide) -> Unit,
    openTimer: () -> Unit, showLyrics: Boolean = true) {
    val queueSelected = side == PlayerSide.QUEUE
    val lyricsSelected = side == PlayerSide.LYRICS
    val raised = AppColors.bgRaisedTranslucent
    val source = player.queueSource?.label()
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        if (showLyrics) {
            AppIconButton(AppIcons.Lyrics, stringResource(R.string.lyrics), { choose(PlayerSide.LYRICS) },
                modifier = Modifier.background(if (lyricsSelected) raised else Color.Transparent, Radius.full)
                    .semantics { selected = lyricsSelected },
                tint = if (lyricsSelected) AppColors.textPrimary else AppColors.ambientMuted)
        } else Spacer(Modifier.width(Size.touch))
        SleepTimerButton(player, openTimer)
        AppIconButton(AppIcons.ListVideo, stringResource(R.string.up_next), { choose(PlayerSide.QUEUE) },
            modifier = Modifier.background(if (queueSelected) raised else Color.Transparent, Radius.full)
                .semantics {
                    selected = queueSelected
                    if (!source.isNullOrBlank()) stateDescription = source
                },
            tint = if (queueSelected) AppColors.textPrimary else AppColors.ambientMuted)
    }
}

/** Same top-bar elements in cover, inner solo and inner right pane. */
@Composable
internal fun PlayerTopBar(player: PlayerModel, collapse: () -> Unit, openMenu: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(Size.touch).padding(horizontal = Space.m)) {
        AppIconButton(AppIcons.ChevronDown, stringResource(R.string.collapse_player), collapse, Modifier.align(Alignment.CenterStart))
        Box(Modifier.align(Alignment.Center)) { MediaSwitch(player) }
        AppIconButton(AppIcons.MoreVertical, stringResource(R.string.song_options), openMenu, Modifier.align(Alignment.CenterEnd))
    }
}

/** Feedback sits in the active content pane, not over playback controls. */
@Composable
internal fun PlayerSnackbar(modifier: Modifier = Modifier) {
    AppSnackbarHost(modifier.widthIn(max = 440.dp).fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s))
}
