package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.ema.musicprototype.ui.theme.*

/** Reusable content container with optional selection/action, independent of feature data. */
@Composable
fun AppCard(modifier: Modifier = Modifier, selected: Boolean = false, enabled: Boolean = true,
    onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Radius.l)
    val color = if (selected) AppColors.bgOverlay else AppColors.bgRaised
    val tint = if (enabled) AppColors.textPrimary else AppColors.textTertiary
    val semantics = modifier.fillMaxWidth().semantics { this.selected = selected }
    val body: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(Space.m), content = content) }
    if (onClick != null) Surface(onClick = onClick, enabled = enabled, modifier = semantics,
        shape = shape, color = color, contentColor = tint, tonalElevation = androidx.compose.ui.unit.Dp(0f), content = body)
    else Surface(modifier = semantics, shape = shape, color = color, contentColor = tint,
        tonalElevation = androidx.compose.ui.unit.Dp(0f), content = body)
}
