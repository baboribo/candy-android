package dev.ema.musicprototype.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.motionShort

/** The playback bar: round ends, no thumb, thicker while held. */
@Composable
fun Playhead(
    fraction: Float,
    onSeek: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSeekCancelled: () -> Unit = {},
    trackColor: Color = AppColors.accentMuted,
) {
    var pressed by remember { mutableStateOf(false) }
    val seek by rememberUpdatedState(onSeek)
    val finish by rememberUpdatedState(onSeekFinished)
    val cancel by rememberUpdatedState(onSeekCancelled)
    val progress = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val thickness by animateDpAsState(if (pressed) Size.playheadPressed else Size.playhead, motionShort(), label = "playhead")
    Box(
        modifier.fillMaxWidth().height(Size.touch).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            if (enabled) setProgress { target ->
                if (!target.isFinite()) false else {
                    seek(target.coerceIn(0f, 1f))
                    finish()
                    true
                }
            } else disabled()
        }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                if (size.width <= 0) return@awaitEachGesture
                pressed = true
                var committed = false
                try {
                    fun at(x: Float) = seek((x / size.width).coerceIn(0f, 1f))
                    down.consume()
                    at(down.position.x)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        at(change.position.x)
                        change.consume()
                        if (!change.pressed) {
                            finish()
                            committed = true
                            break
                        }
                    }
                } finally {
                    pressed = false
                    if (!committed) cancel()
                }
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(thickness).clip(Radius.full).background(trackColor))
        Box(Modifier.fillMaxWidth(progress).height(thickness).clip(Radius.full).background(AppColors.accent))
    }
}
