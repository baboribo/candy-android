package dev.ema.musicprototype.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Motion
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.motionSpec

/**
 * One interaction surface for list rows, menu actions, radio choices and switches.
 * The outer modifier controls placement; content padding is INSIDE the background
 * and touch target. Never put a page/sheet inset around an ordinary clickable row.
 */
@Composable
internal fun AppRowSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    radioSelected: Boolean? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    horizontalContentPadding: Dp,
    verticalContentPadding: Dp = 0.dp,
    minHeight: Dp,
    gap: Dp = Space.m,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val actionable = onClick != null || onCheckedChange != null
    val active = enabled && actionable && (pressed || hovered || focused)
    val target = when {
        active && selected -> AppColors.bgOverlay
        active || selected -> AppColors.bgRaised
        else -> Color.Transparent
    }
    val fill by animateColorAsState(target, motionSpec(Motion.pressMs, LinearEasing), label = "rowFeedback")
    val input = when {
        checked != null && onCheckedChange != null -> Modifier.toggleable(
            value = checked, interactionSource = interaction, indication = null,
            enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange,
        )
        radioSelected != null && onClick != null -> Modifier.selectable(
            selected = radioSelected, interactionSource = interaction, indication = null,
            enabled = enabled, role = Role.RadioButton, onClick = onClick,
        )
        onClick != null -> Modifier.combinedClickable(
            interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick, onClick = onClick,
        )
        else -> Modifier
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = minHeight).background(fill).then(input)
            .padding(horizontal = horizontalContentPadding, vertical = verticalContentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}
