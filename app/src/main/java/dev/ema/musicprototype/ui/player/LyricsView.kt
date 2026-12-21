
package dev.ema.musicprototype.ui.player

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.ema.musicprototype.R
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsExtras
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.AppOutlineButton
import dev.ema.musicprototype.ui.components.AppProgress
import dev.ema.musicprototype.ui.components.AppInlineStatus
import dev.ema.musicprototype.ui.components.AppBadge
import dev.ema.musicprototype.ui.components.AppFeedbackTone
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.motionShort
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Left alone this long after scrolling, the lyrics follow the song again. */
private const val FOLLOW_AGAIN_AFTER_MS = 3_000L
/** Where the line being sung sits, from the top of the lyrics. */
private const val CURRENT_LINE_AT = 1f / 3
/** Lines not being sung (Apple Music dims them rather than hiding them). */
private val OTHER_LINE_ALPHA get() = AppColors.ambientLyricInactive.alpha
/** Lines further from the one being sung are out of focus (as Apple Music): the next ones a little, the rest more. */
private val NearBlur = 1.dp
private val FarBlur = 2.dp
/** How much of the top and bottom of the lyrics fades out. */
private const val EDGE_FADE = 0.1f
/** Readings and translations, a step fainter than their line's words, so the line reads first. */
private const val SECONDARY_ALPHA = 0.7f
/** Background vocals, fainter than their line. */
private const val BACKGROUND_VOCAL_ALPHA = 0.7f
private val SingerPhoto = 20.dp

/**
 * The current song's lyrics, as Apple Music shows them: large lines, the one being sung bright
 * and kept a third of the way down, the rest dimmed and, further away, out of focus; the top and
 * bottom fade out. A tap on a timed line plays from it. Scrolling by hand stops the following
 * (and the blur) for a moment. Plain lyrics just scroll.
 */
@Composable
internal fun LyricsView(
    player: PlayerModel,
    modifier: Modifier = Modifier,
    buttonsAbove: Dp = 0.dp,
    viewportState: LyricsViewportState = rememberLyricsViewportState(player),
    session: PlayerLyricsSession = rememberPlayerLyricsSession(player, true),
    onScrolledByHand: () -> Unit = {},
) {
    val found = session.visibleFound
    val query = session.query
    val making = session.making
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val state = found) {
            is Found.Looking -> AppInlineStatus("", loading = true, details = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    LookingStep(state.step)
                    LookingNotes(state, session.serviceName)
                }
            })
            Found.None -> {
                SideEffect { viewportState.clear() }
                AppInlineStatus(stringResource(R.string.lyrics_none))
            }
            Found.Failed -> AppInlineStatus(stringResource(R.string.lyrics_failed),
                actionLabel = stringResource(R.string.retry), onAction = session::retry)
            is Found.Some -> {
                // Keep only the viewport of the newly validated document. Never retain its text
                // here or use saved scroll state as permission to skip Candy revalidation.
                val sourceVideoId = query?.videoId ?: return@Box
                val identity = remember(sourceVideoId, state.lyrics) { lyricsViewportKey(sourceVideoId, state.lyrics) }
                val viewport = remember(viewportState, identity) { viewportState.prepare(identity) }
                SideEffect { viewportState.commit(viewport) }
                key(identity) {
                    Lines(player, state.lyrics, sourceVideoId, making, buttonsAbove, viewport, onScrolledByHand)
                }
            }
        }
    }
}

/**
 * Where the lyrics are being looked for, in a word. A new step rolls up into place as the old one
 * leaves upward, like a counter turning over.
 */
@Composable
private fun LookingStep(step: LyricsFinder.Step?) {
    val text = when {
        step == null -> stringResource(R.string.lyrics_looking)
        step.timed -> stringResource(R.string.lyrics_looking_timed, step.source)
        else -> stringResource(R.string.lyrics_looking_plain, step.source)
    }
    val stepMove = motionShort<IntOffset>()
    val stepFade = motionShort<Float>()
    AnimatedContent(
        text, label = "lookingStep", modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center,
        transitionSpec = {
            (slideInVertically(stepMove) { it } + fadeIn(stepFade)) togetherWith
                (slideOutVertically(stepMove) { -it } + fadeOut(stepFade)) using SizeTransform(clip = true)
        },
    ) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Message(it) } }
}

/**
 * Under the step: that the service's lyrics are being fetched too (asked from the start, alongside
 * the timed sources), and each source that came back without lyrics, fading in as it does.
 */
@Composable
private fun LookingNotes(state: Found.Looking, serviceName: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        val serviceAsking = state.answers.none { !it.timed } && state.step?.timed != false
        AnimatedVisibility(serviceAsking, enter = fadeIn(motionShort()), exit = fadeOut(motionShort())) {
            Note(stringResource(R.string.lyrics_looking_service_too, serviceName))
        }
        for (answer in state.answers.filter { it.missed }) key(answer.source) {
            val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
            AnimatedVisibility(shown, enter = fadeIn(motionShort()) + expandVertically(motionShort())) {
                Note(
                    when {
                        answer.failed -> stringResource(R.string.lyrics_missed_failed, answer.source)
                        answer.timed -> stringResource(R.string.lyrics_missed_timed, answer.source)
                        else -> stringResource(R.string.lyrics_missed_plain, answer.source)
                    },
                )
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = AppColors.ambientLyricInactive)
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = AppColors.ambientTextSecondary)
}

@Composable
private fun Lines(
    player: PlayerModel,
    lyrics: Lyrics,
    sourceVideoId: String,
    making: Making,
    buttonsAbove: Dp,
    viewport: LyricsViewportState.Document,
    onScrolledByHand: () -> Unit,
) {
    val list = viewport.list
    val graph = LocalGraph.current
    val extras = lyrics.extras
    val voices = remember(lyrics) { voices(lyrics) }
    val showReadings = graph.settings.showReadings.value
    val showTranslation = graph.settings.showTranslation.value
    val media = player.currentVariant
    val timing = remember(lyrics, media, sourceVideoId) { lyrics.playbackTiming(media, sourceVideoId) }
    // Only line changes recompose the list. A media switch also changes the clock, not the lyrics.
    val current by remember(timing) { derivedStateOf { timing.lineAt((player.position * 1000).toLong()) } }
    val static = !timing.canSync || (timing.hasCuts && current == null)
    val touched by list.interactionSource.collectIsDraggedAsState()
    val following = viewport.following
    LaunchedEffect(touched, viewport) {
        if (touched) {
            viewport.pauseFollowing()
            onScrolledByHand()
        } else if (!viewport.following) {
            // Moving between the compact and wide compositions must not restart the
            // follow delay or snap the manual viewport back to the current line.
            delay(viewport.remainingPause(FOLLOW_AGAIN_AFTER_MS))
            viewport.resumeFollowing()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A fold can measure this before the lyrics have a height. An infinite lead cannot be scrolled to.
        val lead = with(LocalDensity.current) {
            if (!maxHeight.value.isFinite() || maxHeight <= 0.dp) 0 else (maxHeight * CURRENT_LINE_AT).roundToPx()
        }
        // The first time straight to the line being sung; from then on, gliding to each next one.
        var placed by remember { mutableStateOf(false) }
        // Again when pronunciation arrives or is turned on or off: the lines above the sung one have changed height.
        LaunchedEffect(timing, current, following, extras, showReadings, showTranslation) {
            val line = current ?: return@LaunchedEffect
            if (!following) return@LaunchedEffect
            if (placed) list.animateScrollToItem(line, scrollOffset = -lead) else list.scrollToItem(line, scrollOffset = -lead)
            placed = true
        }
        LazyColumn(state = list, contentPadding = PaddingValues(vertical = Space.xl), modifier = Modifier.fadingEdges()) {
            itemsIndexed(lyrics.lines) { index, line ->
                val extra = extras?.lines?.get(index)?.let {
                    LyricsExtras.Line(if (showReadings) it.pieces else emptyList(), if (showTranslation) it.translation else "")
                }
                val away = current?.let { abs(index - it) }.takeIf { following }
                LyricLine(
                    line, extra, voices[index], showReadings, showTranslation,
                    sung = static || index == current,
                    blur = when (away) { null, 0 -> 0.dp; 1 -> NearBlur; else -> FarBlur },
                    onClick = timing.seekMs(line)?.let { start -> {
                        // A tap from the old composition must not seek a different media.
                        if (player.currentVariant?.track?.id == media?.track?.id) player.seek(start / 1000.0)
                    } })
            }
            item {
                Column(Modifier.padding(top = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (!lyrics.synced) Footnote(stringResource(R.string.lyrics_unsynced))
                    else if (!timing.canSync) Footnote(stringResource(R.string.lyrics_video_unsynced))
                    Footnote(stringResource(R.string.lyrics_source, lyrics.source))
                    if (lyrics.aiBlocked) Footnote(stringResource(R.string.lyrics_ai_blocked))
                    if (lyrics.aiUnchecked) Footnote(stringResource(R.string.lyrics_ai_unchecked))
                }
            }
        }
        // Status is informational only. The sole settings/retry entry is the top ⋮ sheet.
        if (making != Making.NO) LyricsWorkStatus(
            making, Modifier.align(Alignment.BottomStart).padding(start = Space.xs, bottom = buttonsAbove + Space.xs),
        )
    }
}

/** Keep the in-progress/error indication, without adding a second interactive menu. */
@Composable
private fun LyricsWorkStatus(making: Making, modifier: Modifier) {
    val busy = making == Making.YES
    AppBadge(stringResource(if (busy) R.string.lyrics_ai_working else R.string.lyrics_ai_failed),
        modifier = modifier, tone = if (busy) AppFeedbackTone.INFO else AppFeedbackTone.ERROR,
        icon = if (busy) null else AppIcons.CircleAlert, loading = busy,
        containerColor = AppColors.bgRaisedTranslucent,
        contentColor = if (busy) MaterialTheme.colorScheme.onSurface else dev.ema.musicprototype.ui.theme.AppColors.statusError)
}

/**
 * Who sings a line, as the web editor set it: the side it sits on when [Lyrics.Line.side] is set,
 * and whom to name above it (only where the singers change).
 */
internal data class Voice(val end: Boolean, val named: List<Lyrics.Singer>)

internal fun voices(lyrics: Lyrics): List<Voice> {
    var before = emptyList<String>()
    return lyrics.lines.map { line ->
        val named = if (line.singers.isNotEmpty() && line.singers != before) line.singers.mapNotNull { ref -> lyrics.cast.find { it.ref == ref } } else emptyList()
        if (line.singers.isNotEmpty()) before = line.singers
        Voice(end = line.side == "right", named)
    }
}

/**
 * One line; when known, each word captioned with how it is said, the line's meaning under it, and
 * its background vocals smaller below (as Apple Music does). Who sings it is named where the singer
 * changes, and a second singer's lines sit on the right. A break (an instrumental passage) shows
 * as a note. Plain lyrics are all [sung].
 */
@Composable
private fun LyricLine(
    line: Lyrics.Line, extra: LyricsExtras.Line?, voice: Voice, showReadings: Boolean, showTranslation: Boolean,
    sung: Boolean, blur: Dp, onClick: (() -> Unit)?,
) {
    val base = MaterialTheme.colorScheme.onSurface
    val color by animateColorAsState(if (sung) base else base.copy(alpha = OTHER_LINE_ALPHA), motionShort(), label = "line")
    val type = MaterialTheme.typography
    val align = if (voice.end) TextAlign.End else TextAlign.Start
    Column(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .blur(blur)
            .padding(vertical = Space.l),
        horizontalAlignment = if (voice.end) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (voice.named.isNotEmpty()) Singers(voice.named, color)
        if (extra != null && extra.pieces.any { it.reading.isNotEmpty() }) Captioned(extra.pieces, color, type.headlineSmall, type.labelLarge, voice.end)
        else Text(if (line.isBreak) "♪" else line.text, style = type.headlineSmall, color = color, textAlign = align)
        if (extra != null && extra.translation.isNotBlank()) Text(extra.translation, style = type.titleMedium, color = color.secondary(), textAlign = align)
        line.background?.let { bg ->
            val faint = color.copy(alpha = maxOf(color.alpha * BACKGROUND_VOCAL_ALPHA, OTHER_LINE_ALPHA))
            if (showReadings && bg.pieces.any { it.reading.isNotEmpty() }) Captioned(bg.pieces, faint, type.titleMedium, type.labelSmall, voice.end)
            else Text(bg.text, style = type.titleMedium, color = faint, textAlign = align)
            if (showTranslation && bg.translation.isNotBlank()) Text(bg.translation, style = type.bodyMedium, color = faint.secondary(), textAlign = align)
        }
    }
}

/** The singers of the lines that follow: a small photo (or the name's first letter) and the name. */
@Composable
private fun Singers(singers: List<Lyrics.Singer>, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
        for (singer in singers) {
            Box(Modifier.size(SingerPhoto).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Text(singer.name.take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                if (singer.image != null) AsyncImage(singer.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Text(singer.label, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

/**
 * A line as its pieces, each with its reading under it from its left edge (as Apple Music's Sing
 * lyrics), wrapping between pieces; the words keep one top line, so a reading never pushes them apart.
 */
@Composable
private fun Captioned(pieces: List<LyricsExtras.Piece>, color: Color, textStyle: TextStyle, readingStyle: TextStyle, end: Boolean) {
    FlowRow(itemVerticalAlignment = Alignment.Top, horizontalArrangement = if (end) Arrangement.End else Arrangement.Start) {
        for (piece in pieces) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(piece.text, style = textStyle, color = color)
                if (piece.reading.isNotEmpty()) Text(piece.reading, style = readingStyle, color = color.secondary(), maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun Color.secondary() = copy(alpha = maxOf(alpha * SECONDARY_ALPHA, OTHER_LINE_ALPHA))

/**
 * Fades the top and bottom [EDGE_FADE] of what is drawn, so lines slide in and out softly.
 * A zero-size layer (the list measured mid-fold, before it has a height) cannot be an offscreen buffer.
 */
private fun Modifier.fadingEdges() = graphicsLayer {
    compositingStrategy = if (size.width > 0f && size.height > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    drawContent()
    if (size.width <= 0f || size.height <= 0f) return@drawWithContent
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, EDGE_FADE to Color.Black, 1 - EDGE_FADE to Color.Black, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun Footnote(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = AppColors.ambientTextSecondary)
}
