package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/** Menu surface: overlay color, items at least 48dp. */
@Composable
fun AppMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        containerColor = AppColors.bgOverlay,
        shape = RoundedCornerShape(Radius.xl),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        content = content,
    )
}

@Composable
fun AppMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    AppRowSurface(
        modifier = modifier.widthIn(min = 112.dp, max = 280.dp),
        onClick = onClick, enabled = enabled, minHeight = Size.touch,
        horizontalContentPadding = Space.l, verticalContentPadding = Space.s,
    ) {
        val tint = if (enabled) AppColors.textPrimary else AppColors.textTertiary
        CompositionLocalProvider(LocalContentColor provides tint) {
            if (leadingIcon != null) Box(Modifier.size(Size.menuIcon), contentAlignment = Alignment.Center) { leadingIcon() }
            Box(Modifier.weight(1f)) { ProvideTextStyle(AppType.body) { text() } }
        }
    }
}
