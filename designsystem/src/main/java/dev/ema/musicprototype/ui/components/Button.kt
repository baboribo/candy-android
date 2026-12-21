package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/** The one filled action on a screen. Accent fill, dark label. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    busy: Boolean = false,
) {
    val bg = if (enabled && !busy) AppColors.accent else AppColors.accent.copy(alpha = 0.38f)
    val source = remember { MutableInteractionSource() }
    val fill = controlFeedback(source, enabled && !busy, pressedColor = AppColors.textSecondary, idleColor = bg)
    Row(
        modifier.widthIn(min = Size.touch).heightIn(min = Size.touch).clip(Radius.full).background(fill)
            .clickable(interactionSource = source, indication = null, enabled = enabled && !busy, onClick = onClick, role = Role.Button)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (busy) AppProgress(Modifier.size(Size.icon), color = AppColors.bgBase)
        else {
            if (icon != null) {
                Icon(icon, null, Modifier.size(Size.icon), tint = AppColors.bgBase)
                Spacer(Modifier.width(Space.s))
            }
            Text(text, style = AppType.titleS, color = AppColors.bgBase, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Bordered action. The border is the 1dp subtle line. */
@Composable
fun AppOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val color = if (enabled) AppColors.textPrimary else AppColors.textTertiary
    val source = remember { MutableInteractionSource() }
    val fill = controlFeedback(source, enabled, pressedColor = AppColors.bgRaised)
    Row(
        modifier.widthIn(min = Size.touch).heightIn(min = Size.touch).clip(Radius.full).background(fill)
            .border(1.dp, if (enabled) AppColors.lineStrong else AppColors.lineStrong.copy(alpha = 0.38f), Radius.full)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick, role = Role.Button)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(Size.icon), tint = color)
            Spacer(Modifier.width(Space.s))
        }
        Text(text, style = AppType.body, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A verb with no fill and no border. */
@Composable
fun AppTextButton(
    text: String, modifier: Modifier = Modifier, enabled: Boolean = true,
    color: Color = AppColors.textPrimary, style: TextStyle = AppType.titleS,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val fill = controlFeedback(source, enabled, pressedColor = AppColors.bgRaised)
    Box(
        modifier.widthIn(min = Size.touch).heightIn(min = Size.touch).clip(Radius.full).background(fill)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick, role = Role.Button)
            .padding(horizontal = Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = style, color = if (enabled) color else AppColors.textTertiary,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
