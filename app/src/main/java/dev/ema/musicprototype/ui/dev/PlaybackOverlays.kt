package dev.ema.musicprototype.ui.dev

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.playback.ExoPlaybackEngine
import dev.ema.musicprototype.playback.PlaybackEvents
import dev.ema.musicprototype.ui.player.time
import dev.ema.musicprototype.ui.theme.Space
import kotlinx.coroutines.delay

/**
 * Developer overlays drawn over the whole app (touches pass through to what's underneath):
 * a panel with what plays now, and a timeline of the last minute of playback events.
 * Both read the engine and the event history a few times a second while shown.
 */
@Composable
fun PlaybackOverlays(
    engine: ExoPlaybackEngine,
    events: PlaybackEvents,
    showInfo: Boolean,
    showTimeline: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!showInfo && !showTimeline) return
    var stats by remember { mutableStateOf(engine.stats()) }
    var recent by remember { mutableStateOf(emptyList<PlaybackEvents.Event>()) }
    var now by remember { mutableLongStateOf(events.clock()) }
    // The timeline's buffer line: how far ahead audio was downloaded, sampled at each refresh.
    val buffer = remember { mutableStateListOf<BufferSample>() }
    LaunchedEffect(engine, events) {
        while (true) {
            stats = engine.stats()
            now = events.clock()
            recent = events.recent(WINDOW_MILLIS)
            buffer.add(BufferSample(now, stats.bufferedAheadMs))
            buffer.removeAll { it.at < now - WINDOW_MILLIS }
            delay(REFRESH_MILLIS)
        }
    }
    Column(
        modifier.widthIn(max = MaxWidth)
            .background(Background, RoundedCornerShape(Space.s))
            .padding(Space.s),
    ) {
        if (showInfo) InfoPanel(stats)
        if (showTimeline) Timeline(recent, buffer, now)
    }
}

private class BufferSample(val at: Long, val aheadMillis: Long)

@Composable
private fun InfoPanel(stats: ExoPlaybackEngine.Stats) {
    val id = stats.trackId ?: return Line(stringResource(R.string.overlay_nothing))
    Line("$id · ${stats.state} · ${if (stats.playing) "▶" else "Ⅱ"}")
    Line(stringResource(R.string.overlay_buffer, stats.bufferedAheadMs / 1000.0, time(stats.positionMs / 1000.0)))
    Line(stats.nextId?.let { stringResource(R.string.overlay_next, it) } ?: stringResource(R.string.overlay_next_none))
    if (stats.stream.isNotEmpty()) Line(stringResource(R.string.overlay_stream, stats.stream))
    if (stats.resolveTimings.isNotEmpty()) {
        Line(stringResource(R.string.overlay_timings, stats.resolveTimings.entries.joinToString(" ") { "${it.key} ${it.value}" } + " ms"))
    }
    if (stats.audio.isNotEmpty()) Line(stringResource(R.string.overlay_decoder, stats.audio))
    if (stats.video.isNotEmpty()) Line(stringResource(R.string.overlay_video, stats.video))
}

/**
 * One row per kind of event on a shared time axis (the last minute, now at the right edge),
 * under a line for the buffer. Spans (finding a track, downloading a range) are bars as long
 * as they took; instant events are thin marks. The latest few events are spelled out below.
 */
@Composable
private fun ColumnScope.Timeline(events: List<PlaybackEvents.Event>, buffer: List<BufferSample>, now: Long) {
    Lane(stringResource(R.string.overlay_lane_buffer)) { BufferLine(buffer, now) }
    for (kind in PlaybackEvents.Kind.entries) {
        val color = LaneColors.getValue(kind)
        Lane(stringResource(laneLabel(kind))) {
            Canvas(Modifier.fillMaxWidth().height(LaneHeight)) {
                fun x(at: Long) = size.width * (1f - (now - at).toFloat() / WINDOW_MILLIS)
                for (event in events) {
                    if (event.kind != kind) continue
                    val start = x(event.at - event.durationMillis).coerceAtLeast(0f)
                    val width = (x(event.at) - start).coerceAtLeast(MinMarkWidth.toPx())
                    drawRect(color, Offset(start, 0f), Size(width, size.height))
                }
            }
        }
    }
    Line(stringResource(R.string.overlay_axis), Modifier.align(Alignment.End))
    for (event in events.takeLast(SPELLED_OUT)) Line("${event.kind} ${event.text}")
}

@Composable
private fun BufferLine(samples: List<BufferSample>, now: Long) {
    Canvas(Modifier.fillMaxWidth().height(LaneHeight * 2)) {
        if (samples.size < 2) return@Canvas
        // Scaled to the most buffered in view, at least BUFFER_SCALE_MILLIS so a small buffer looks small.
        val top = maxOf(BUFFER_SCALE_MILLIS, samples.maxOf { it.aheadMillis }).toFloat()
        val path = Path()
        samples.forEachIndexed { i, sample ->
            val point = Offset(size.width * (1f - (now - sample.at).toFloat() / WINDOW_MILLIS), size.height * (1f - sample.aheadMillis / top))
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(path, BufferColor, style = Stroke(width = 2.dp.toPx()))
    }
}

@Composable
private fun Lane(label: String, content: @Composable () -> Unit) {
    Row(Modifier.padding(vertical = LaneGap), verticalAlignment = Alignment.CenterVertically) {
        Line(label, Modifier.width(LabelWidth))
        content()
    }
}

@Composable
private fun Line(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis)

private fun laneLabel(kind: PlaybackEvents.Kind) = when (kind) {
    PlaybackEvents.Kind.RESOLVE -> R.string.overlay_lane_resolve
    PlaybackEvents.Kind.CHUNK -> R.string.overlay_lane_chunk
    PlaybackEvents.Kind.PLAYER -> R.string.overlay_lane_player
    PlaybackEvents.Kind.ERROR -> R.string.overlay_lane_error
}

private const val WINDOW_MILLIS = 60_000L
private const val REFRESH_MILLIS = 500L
private const val BUFFER_SCALE_MILLIS = 30_000L
/** How many of the latest events are written out under the timeline. */
private const val SPELLED_OUT = 4

/** Narrow enough to leave the navigation rail and most of the page visible on a wide screen. */
private val MaxWidth = 480.dp
private val LaneHeight = 8.dp
private val LaneGap = 2.dp
private val LabelWidth = 56.dp
private val MinMarkWidth = 2.dp

// A fixed dark palette: the overlay sits over every screen, light or dark, and must stay readable.
private val Background = Color.Black.copy(alpha = 0.72f)
private val BufferColor = Color.White
private val LaneColors = mapOf(
    PlaybackEvents.Kind.RESOLVE to Color(0xFF64B5F6),
    PlaybackEvents.Kind.CHUNK to Color(0xFF81C784),
    PlaybackEvents.Kind.PLAYER to Color(0xFFFFD54F),
    PlaybackEvents.Kind.ERROR to Color(0xFFE57373),
)
