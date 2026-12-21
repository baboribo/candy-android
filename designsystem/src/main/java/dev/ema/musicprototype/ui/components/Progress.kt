package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import dev.ema.musicprototype.ui.theme.Radius
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Size

/** A small ring for a button or a short wait. Not a full-screen spinner. */
@Composable
fun AppProgress(modifier: Modifier = Modifier, color: Color = AppColors.textSecondary) {
    CircularProgressIndicator(modifier.size(Size.icon), color = color, strokeWidth = 2.dp, trackColor = Color.Transparent)
}

/** Determinate progress, not a seek control. No input or fake interaction. */
@Composable
fun AppLinearProgress(fraction: Float, modifier: Modifier = Modifier) {
    val value = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    Box(modifier.fillMaxWidth().height(Size.playhead).clip(Radius.full).background(AppColors.accentMuted)
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f) }) {
        Box(Modifier.fillMaxWidth(value).fillMaxHeight().clip(Radius.full).background(AppColors.accent))
    }
}
