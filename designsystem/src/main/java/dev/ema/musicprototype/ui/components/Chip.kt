package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius

private val ChipPadding = 14.dp

/** Filter chip: 32dp pill. Selected is the light fill with dark text. */
@Composable
fun AppChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, raisedColor: androidx.compose.ui.graphics.Color = AppColors.bgRaised) {
    val source = remember { MutableInteractionSource() }
    val fill = controlFeedback(source, enabled, pressedColor = if (selected) AppColors.textSecondary else AppColors.bgOverlay,
        idleColor = if (selected) AppColors.accent else raisedColor)
    Box(
        modifier.height(32.dp).alpha(if (enabled) 1f else .4f).clip(Radius.full)
            .background(fill)
            .selectable(selected = selected, interactionSource = source, indication = null, enabled = enabled,
                onClick = onClick, role = Role.Button)
            .padding(horizontal = ChipPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = AppType.label, color = if (selected) AppColors.bgBase else AppColors.textPrimary, maxLines = 1)
    }
}
