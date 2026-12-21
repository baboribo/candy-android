@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.ema.musicprototype.ui.theme.*

/** Supplementary help; anchor must still have its own accessible label. */
@Composable
fun AppTooltip(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        state = rememberTooltipState(), modifier = modifier,
        tooltip = {
            PlainTooltip(shape = RoundedCornerShape(Radius.m), containerColor = AppColors.bgOverlay,
                contentColor = AppColors.textPrimary) { Text(label, style = AppType.bodyS) }
        }, content = content)
}
