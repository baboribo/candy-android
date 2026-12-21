@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)

package dev.ema.musicprototype.ui.player

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.Playhead
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.AppSettings
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.playback.RepeatMode
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.sharedPlayerArt
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Motion
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.animationsEnabled
import dev.ema.musicprototype.ui.theme.motionMedium
import dev.ema.musicprototype.ui.theme.motionShort
import dev.ema.musicprototype.ui.theme.motionSpec
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** The service's videos are 16:9. */
internal const val VIDEO_ASPECT = 16f / 9f

/** Paused artwork steps back to this size. */
internal const val PAUSED_ART_SCALE = 0.9f

// The controls the full player and the side pane share: 노래/동영상, the song menu, the body
// (art, title, like, position) and the transport.

/**
 * YouTube Music's 노래/동영상 switch. Entries the service didn't pair keep it visible but
 * disabled, and say why to screen readers.
 */
@Composable
internal fun MediaSwitch(player: PlayerModel) {
    val enabled = player.canSwitchMedia
    val showingVideo = player.isShowingVideo
    val unavailable = stringResource(if (showingVideo) R.string.no_song else R.string.no_video)
    val rail = if (enabled) AppColors.scrim else AppColors.ambientRailDisabled
    val thumb = if (enabled) AppColors.ambientSelection else AppColors.ambientSelectionDisabled
    val selection by animateDpAsState(if (showingVideo) Size.touch else 0.dp, motionShort(), label = "mediaSelection")

    // The 36dp visible pill leaves the two 48dp touch targets intact.
    Box(
        Modifier.size(Size.touch * 2, Size.touch).semantics { if (!enabled) stateDescription = unavailable },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(Size.touch - Space.m).clip(Radius.full).background(rail)) {
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = Space.xs / 2 + selection)
                    .size(Size.touch - Space.xs, Size.touch - Space.l)
                    .background(thumb, Radius.full),
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            listOf(false to stringResource(R.string.kind_song), true to stringResource(R.string.kind_video)).forEach { (video, label) ->
                val selected = showingVideo == video
                val tint = if (selected) AppColors.textPrimary else AppColors.ambientMuted
                Box(
                    Modifier.size(Size.touch).clip(Radius.full).selectable(
                        selected = selected, enabled = enabled, role = Role.RadioButton,
                        onClick = { player.showVideo(video) },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (video) AppIcons.SquarePlay else AppIcons.Headphones, label,
                        Modifier.size(Size.mediaSwitchIcon),
                        tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                    )
                }
            }
        }
    }
}

/** The header's art height with lyrics showing (Material's list image size). */
private val HeaderArt = 56.dp
/** With lyrics showing, the controls step aside after this long untouched (as Apple Music's do). */
private const val HIDE_CONTROLS_AFTER_MS = 3_000L
/** While they are hidden, a tap this close to the bottom brings them back. */
private val ShowControlsZone = 96.dp

/**
 * Art, title with like, position and transport: the body shared by the full player and the pane.
 * With [lyrics] (the full player's 가사), the art and the title with like move up into one header
 * row, as in Apple Music, and the lyrics fill the room below. The art and the title are the same
 * pieces in both places (movable content), so they slide and resize from one to the other.
 * The controls — position, transport and whatever the caller puts [below] them — then step down
 * out of the way after a few seconds untouched, or as soon as the lyrics are scrolled, giving the
 * lyrics the room; a tap at the bottom brings them back.
 */
/**
 * The art, or the video's picture; paused, it steps back a little. Its corners follow [compact]
 * (0 full size, 1 the lyrics header), read while drawing only.
 */
@Composable
internal fun NowPlayingArt(player: PlayerModel, compact: () -> Float, modifier: Modifier) {
    val track = player.currentTrack ?: return
    val scale by animateFloatAsState(if (player.isPlaying) 1f else PAUSED_ART_SCALE, motionMedium(), label = "artScale")
    val ambient = LocalPlayerAmbient.current
    val frame = Modifier.sharedPlayerArt().then(modifier)
        .ambientBounds(ambient,AmbientBoundsSlot.MEDIA)
        .graphicsLayer {
        scaleX = scale; scaleY = scale
        shape = RoundedCornerShape(lerp(FullArtCorner, HeaderArtCorner, compact()))
        clip = true
    }
    val engine = LocalGraph.current.engine
    if (player.playsVideo && engine != null) {
        VideoPicture(player, engine, frame) { ArtworkImage(track.artwork, RectangleShape, Modifier.fillMaxSize(), square = false) }
    } else {
        ArtworkImage(track.artwork, RectangleShape, frame, square = false)
    }
}

/** Opens [id]'s page on a tap, read out as [label]; nothing without an id. */
private fun Modifier.link(id: String?, label: String, open: (String) -> Unit): Modifier =
    if (id == null) this else clickable(onClickLabel = label) { open(id) }

/** Full player art uses [Radius.l]; the lyrics header uses [Radius.s]. */
private val FullArtCorner = Radius.l
private val HeaderArtCorner = Radius.s

/**
 * Title and artist with like; their text size follows [compact] (recomposing only while it moves).
 * The title opens the album and the artist the artist's page, as the ⋮ menu does (leaving the
 * full player); a video without either isn't a link.
 */
@Composable
internal fun TitleRow(player: PlayerModel, compact: () -> Float, modifier: Modifier) {
    val track = player.currentTrack ?: return
    val navigator = LocalNavigator.current
    val type = MaterialTheme.typography
    val t = compact()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            key(track.id) {
                MarqueeTitle(
                    track.title, style = lerp(AppType.titleL, type.titleMedium, t),
                    modifier = Modifier.link(track.releaseId, stringResource(R.string.go_to_album)) { navigator.navigate(Route.ReleasePage(it)) },
                )
            }
            Text(
                track.artist, style = lerp(AppType.body, type.bodyMedium, t), color = AppColors.ambientTextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.link(track.artistId, stringResource(R.string.go_to_artist)) { navigator.navigate(Route.ArtistPage(it)) },
            )
        }
        LikeButton(player)
    }
}

private const val TITLE_MARQUEE_PAUSE_MS = 1_500
private val TitleMarqueeVelocity = 30.dp

/** The next copy reaches exactly the first copy's starting position, then waits before moving again. */
@Composable
internal fun MarqueeTitle(title: String, style: TextStyle, modifier: Modifier = Modifier) {
    if (!animationsEnabled()) {
        Text(title, modifier = modifier, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    var textWidth by remember { mutableIntStateOf(0) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    val overflowing = viewportWidth > 0 && textWidth > viewportWidth
    val distance = textWidth + viewportWidth / 3
    val travelMs = with(LocalDensity.current) {
        (distance / TitleMarqueeVelocity.toPx() * 1_000).roundToInt().coerceAtLeast(3)
    }
    val progress = if (overflowing) key(title, distance, travelMs) {
        val rampMs = minOf(Motion.mediumMs, travelMs / 3)
        // Quadratic ramps join the constant-speed middle with the same velocity.
        val rampFraction = rampMs / (2f * (travelMs - rampMs))
        val transition = rememberInfiniteTransition(label = "playerTitleMarquee")
        transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(keyframes {
                durationMillis = TITLE_MARQUEE_PAUSE_MS + travelMs
                0f at TITLE_MARQUEE_PAUSE_MS using Easing { t -> t * t }
                rampFraction at (TITLE_MARQUEE_PAUSE_MS + rampMs) using LinearEasing
                (1f - rampFraction) at (durationMillis - rampMs) using Easing { t -> 1f - (1f - t) * (1f - t) }
                1f at durationMillis
            }),
            label = "titleScroll",
        )
    } else null

    Layout(
        modifier = modifier.semantics { text = AnnotatedString(title) }.clipToBounds()
            .onSizeChanged { viewportWidth = it.width },
        content = {
            Text(title, style = style, maxLines = 1, softWrap = false,
                modifier = Modifier.onSizeChanged { textWidth = it.width }.clearAndSetSemantics {})
            if (overflowing) Text(title, style = style, maxLines = 1, softWrap = false,
                modifier = Modifier.clearAndSetSemantics {})
        },
    ) { measurables, constraints ->
        val unbounded = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0)
        val first = measurables.first().measure(unbounded)
        val second = measurables.getOrNull(1)?.measure(unbounded)
        val width = constraints.constrainWidth(first.width)
        val height = constraints.constrainHeight(first.height)
        layout(width, height) {
            val stride = first.width + width / 3
            val shift = if (second != null && first.width > width) (stride * (progress?.value ?: 0f)).roundToInt() else 0
            first.placeRelative(-shift, 0)
            if (first.width > width) second?.placeRelative(stride - shift, 0)
        }
    }
}

@Composable
internal fun LikeButton(player: PlayerModel) {
    val liked = player.currentTrackLikeState
    AppIconButton(
        if (liked == true) AppIcons.HeartFilled else AppIcons.Heart,
        stringResource(when (liked) {
            true -> R.string.unlike
            false -> R.string.liked
            null -> R.string.liked_unknown
        }),
        onClick = player::toggleFavorite,
        enabled = !player.isCurrentTrackLikeWriting,
    )
}

/** Follows playback, previews a drag locally, and only seeks on release. */
@Composable
internal fun Position(player: PlayerModel, showRemaining: AppSettings.Flag = LocalGraph.current.settings.showRemainingTime) {
    val entryId = player.currentItem?.id
    val mediaId = player.currentTrack?.id
    key(entryId, mediaId) {
        val duration = player.duration
        var preview by remember { mutableStateOf<Double?>(null) }
        val shown = (preview ?: player.position).let { if (duration > 0) it.coerceIn(0.0, duration) else it }
        Playhead(
            fraction = if (duration > 0) (shown / duration).toFloat() else 0f,
            onSeek = { preview = it * player.duration },
            onSeekFinished = {
                val target = preview
                preview = null
                // A drag belongs to the media that was on screen when it started.
                if (target != null && player.currentItem?.id == entryId && player.currentTrack?.id == mediaId && player.duration > 0) {
                    player.seek(target)
                }
            },
            onSeekCancelled = { preview = null },
            enabled = duration > 0,
            trackColor = if (duration > 0) AppColors.ambientTrack else AppColors.ambientTrackDisabled,
            modifier = Modifier.description(stringResource(R.string.position)),
        )
        Row {
            Text(time(shown), style = AppType.label, color = AppColors.ambientTextSecondary)
            Spacer(Modifier.weight(1f))
            val remaining = showRemaining.value
            val display = when {
                duration <= 0 -> "--:--"
                remaining -> "-${time((duration - shown).coerceAtLeast(0.0))}"
                else -> time(duration)
            }
            val toggleLabel = stringResource(if (remaining) R.string.show_total_time else R.string.show_remaining_time)
            val timeLabel = stringResource(if (remaining) R.string.remaining_time else R.string.total_time)
            Text(
                display, style = AppType.label, color = AppColors.ambientTextSecondary, textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = Size.touch).clickable(
                    enabled = duration > 0, role = Role.Button, onClickLabel = toggleLabel,
                    onClick = { showRemaining.value = !showRemaining.value },
                ).semantics { stateDescription = timeLabel },
            )
        }
    }
}

/** The playhead and its controls can sit under one pane or span both. */
@Composable
internal fun PlayerTransport(player: PlayerModel) {
    Spacer(Modifier.height(Space.l))
    Position(player)
    Transport(player)
}

/** Shuffle · previous · play/pause · next · repeat. Play is the filled circle. */
@Composable
internal fun Transport(player: PlayerModel) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val touchWidth = with(density) { Size.touch.roundToPx() }
        val playWidth = with(density) { Size.play.roundToPx() }
        val skipWidth = with(density) { Size.transportSkipTouch.roundToPx() }
        val standardRow = constraints.maxWidth >= touchWidth * 2 + skipWidth * 2 + playWidth
        val singleRow = constraints.maxWidth >= touchWidth * 4 + playWidth
        val skipTouch = if (standardRow) Size.transportSkipTouch else Size.touch
        val glyphSize = if (standardRow) Size.transportIcon else Size.icon
         FlowRow(
            Modifier.fillMaxWidth().padding(top = if (standardRow) Space.m else Space.s, bottom = if (standardRow) Space.l else Space.s),
            horizontalArrangement = if (singleRow) Arrangement.SpaceBetween else Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(Space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
            maxItemsInEachRow = if (singleRow) 5 else 3,
        ) {
            AppIconButton(
                AppIcons.Shuffle, stringResource(R.string.shuffle), player::toggleShuffle,
                modifier = Modifier.semantics { toggleableState = ToggleableState(player.isShuffling) },
                tint = if (player.isShuffling) AppColors.accent else AppColors.ambientMuted,
            )
            AppIconButton(AppIcons.SkipBackFilled, stringResource(R.string.previous_song), player::previous,
                enabled = player.canGoPrevious, touchSize = skipTouch, iconSize = glyphSize)
            dev.ema.musicprototype.ui.components.AppTransportPlayButton(
                if (player.isPlaying) AppIcons.PauseFilled else AppIcons.PlayFilled,
                stringResource(if (player.isPlaying) R.string.pause else R.string.play),
                player::togglePlayPause, iconSize = glyphSize,
            )
            AppIconButton(AppIcons.SkipForwardFilled, stringResource(R.string.next_song), player::next,
                enabled = player.canGoNext, touchSize = skipTouch, iconSize = glyphSize)
            val repeat = player.repeatMode
            val repeatState = stringResource(when (repeat) {
                RepeatMode.OFF -> R.string.repeat_off
                RepeatMode.ALL -> R.string.repeat_all
                RepeatMode.ONE -> R.string.repeat_one
            })
            AppIconButton(
                if (repeat == RepeatMode.ONE) AppIcons.Repeat1 else AppIcons.Repeat,
                stringResource(R.string.repeat), player::toggleRepeat,
                modifier = Modifier.semantics { stateDescription = repeatState },
                tint = if (repeat == RepeatMode.OFF) AppColors.ambientMuted else AppColors.accent,
            )
        }
    }
}
