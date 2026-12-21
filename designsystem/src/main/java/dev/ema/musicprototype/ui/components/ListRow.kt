package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/**
 * A flat list row. [selected] tints the background; there is no grouped card shape.
 */
@Composable
fun AppListRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    leadingContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    horizontalContentPadding: Dp = pageMargin,
    minHeight: Dp = Size.row,
    verticalContentPadding: Dp = 0.dp,
    contentGap: Dp = Space.m,
    labelGap: Dp = 0.dp,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    headlineContent: @Composable () -> Unit,
) {
    val primary = if (enabled) AppColors.textPrimary else AppColors.textTertiary
    AppRowSurface(
        modifier = modifier, onClick = onClick, onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel, selected = selected, enabled = enabled,
        checked = checked, onCheckedChange = onCheckedChange,
        horizontalContentPadding = horizontalContentPadding, verticalContentPadding = verticalContentPadding,
        minHeight = minHeight, gap = contentGap,
    ) {
        CompositionLocalProvider(LocalContentColor provides primary) { leadingContent?.invoke() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(labelGap)) {
            CompositionLocalProvider(LocalContentColor provides primary) {
                ProvideTextStyle(AppType.titleS) { headlineContent() }
            }
            CompositionLocalProvider(LocalContentColor provides AppColors.textSecondary) {
                ProvideTextStyle(AppType.bodyS) { supportingContent?.invoke() }
            }
        }
        CompositionLocalProvider(LocalContentColor provides primary) { trailingContent?.invoke() }
    }
}
