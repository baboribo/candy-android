package dev.ema.musicprototype.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import dev.ema.musicprototype.ui.theme.Motion
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.motionSpec

/** Preserve the 72dp transport target and its previously approved scale feedback. */
@Composable
fun AppTransportPlayButton(icon: ImageVector, description: String, onClick: () -> Unit,
    iconSize: Dp = Size.transportIcon, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f,
        motionSpec(Motion.pressMs, LinearEasing), label = "playPress")
    FilledIconButton(
        onClick = onClick, interactionSource = interaction, shape = CircleShape,
        modifier = modifier.size(Size.play).description(description)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) { Icon(icon, null, Modifier.size(iconSize)) }
}
