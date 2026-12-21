package dev.ema.musicprototype.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.motionShort

/** On is the light track and a dark thumb. Off is the muted track. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, clicks: Boolean = true) {
    val shown = checked && enabled
    val end = Size.switchWidth - Size.switchThumb - Size.switchInset * 2
    val travel by animateDpAsState(if (shown) end else 0.dp, motionShort(), label = "switch")
    val touch = if (clicks) Modifier.size(Size.touch).toggleable(
        value = shown, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange,
    ) else Modifier
    Box(modifier.then(touch), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(Size.switchWidth).height(Size.switchHeight).alpha(if (enabled) 1f else .4f)
                .clip(Radius.full).background(if (shown) AppColors.accent else AppColors.accentMuted),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.padding(start = Size.switchInset).offset(x = travel).size(Size.switchThumb)
                    .clip(CircleShape).background(if (shown) AppColors.bgBase else AppColors.textSecondary),
            )
        }
    }
}
