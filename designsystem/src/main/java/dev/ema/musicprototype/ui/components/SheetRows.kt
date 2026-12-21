package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/** Figma Target/Sheet action row and Target/Account action, with the same 15sp labels,
 * 22dp leading icon, 16dp gap and 24dp interior inset. A trailing chevron is
 * reserved for navigation. The account variant retains its 56dp height. */
@Composable
fun AppSheetActionRow(
    label: String,
    leadingIcon: ImageVector,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null,
    minHeight: Dp = Size.touch,
    onClick: () -> Unit,
) {
    val tint = if (enabled) AppColors.textPrimary else AppColors.textTertiary
    AppRowSurface(
        modifier = modifier, onClick = onClick, enabled = enabled,
        horizontalContentPadding = SheetMetrics.contentPadding, verticalContentPadding = Space.s,
        minHeight = minHeight, gap = Space.l,
    ) {
        Icon(leadingIcon, null, Modifier.size(Size.menuIcon), tint = tint)
        Text(label, Modifier.weight(1f), style = AppType.body, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (trailingIcon != null) Icon(trailingIcon, null, Modifier.size(Size.icon), tint = tint)
    }
}

@Composable
fun AppSheetSwitchRow(label: String, value: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    AppRowSurface(
        checked = value && enabled, onCheckedChange = change, enabled = enabled,
        horizontalContentPadding = SheetMetrics.contentPadding, verticalContentPadding = Space.s,
        minHeight = Size.touch,
    ) {
        Text(label, Modifier.weight(1f), style = AppType.body,
            color = if (enabled) AppColors.textPrimary else AppColors.textTertiary,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        AppSwitch(value && enabled, change, enabled = enabled, clicks = false)
    }
}

@Composable
fun AppSheetChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    AppRowSurface(
        radioSelected = selected, onClick = onClick, horizontalContentPadding = SheetMetrics.contentPadding,
        verticalContentPadding = Space.s, minHeight = Size.touch,
    ) {
        Text(label, Modifier.weight(1f), style = AppType.body, color = AppColors.textPrimary)
        if (selected) Icon(AppIcons.Check, null, Modifier.size(Size.selectionIcon), tint = AppColors.textPrimary)
    }
}
