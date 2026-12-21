package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Size

/** The same icon touch surface can contain a vector, avatar, or other small glyph. */
@Composable
fun AppIconTarget(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    touchSize: Dp = Size.touch,
    pressedColor: Color = AppColors.bgOverlay,
    idleColor: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val fill = controlFeedback(source, enabled, pressedColor, idleColor)
    Box(
        modifier.size(touchSize).clip(CircleShape).background(fill)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick, role = Role.Button)
            .description(description),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Icon with a 48dp target and no container. */
@Composable
fun AppIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
    touchSize: Dp = Size.touch,
    iconSize: Dp = Size.icon,
) {
    AppIconTarget(description, onClick, modifier, enabled, touchSize) {
        Icon(icon, null, Modifier.size(iconSize), tint = if (enabled) tint else tint.copy(alpha = 0.38f))
    }
}

/** Filled primary icon action, using the same interaction surface and explicit size token. */
@Composable
fun AppFilledIconButton(
    icon: ImageVector, description: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
    touchSize: Dp = Size.detailPlay, iconSize: Dp = Size.detailPlayIcon,
) {
    AppIconTarget(description, onClick, modifier, enabled, touchSize,
        pressedColor = AppColors.textSecondary,
        idleColor = if (enabled) AppColors.accent else AppColors.accent.copy(alpha = .38f)) {
        Icon(icon, null, Modifier.size(iconSize), tint = AppColors.bgBase)
    }
}
