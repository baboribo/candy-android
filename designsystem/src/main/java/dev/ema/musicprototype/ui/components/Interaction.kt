package dev.ema.musicprototype.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Motion
import dev.ema.musicprototype.ui.theme.motionSpec

@Composable
internal fun controlFeedback(
    source: MutableInteractionSource, enabled: Boolean,
    pressedColor: Color = AppColors.bgOverlay, idleColor: Color = Color.Transparent,
): Color {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val color by animateColorAsState(
        if (enabled && (pressed || focused || hovered)) pressedColor else idleColor,
        motionSpec(Motion.pressMs, LinearEasing), label = "controlFeedback",
    )
    return color
}
