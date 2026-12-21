package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*

enum class AppFeedbackTone { INFO, SUCCESS, WARNING, ERROR }

private val AppFeedbackTone.icon: ImageVector get() = when (this) {
    AppFeedbackTone.INFO -> AppIcons.Info
    AppFeedbackTone.SUCCESS -> AppIcons.CircleCheck
    AppFeedbackTone.WARNING -> AppIcons.TriangleAlert
    AppFeedbackTone.ERROR -> AppIcons.CircleAlert
}
private val AppFeedbackTone.tint: Color get() = when (this) {
    AppFeedbackTone.INFO, AppFeedbackTone.SUCCESS -> AppColors.textPrimary
    AppFeedbackTone.WARNING -> AppColors.statusWarning
    AppFeedbackTone.ERROR -> AppColors.statusError
}

/** Inline banner, with an optional real action. Success remains monochrome. */
@Composable
fun AppAlert(title: String, message: String, tone: AppFeedbackTone,
    modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(Radius.m)
    Row(modifier.fillMaxWidth().background(AppColors.bgRaised, shape)
        .border(1.dp, AppColors.lineSubtle, shape).padding(Space.m)
        .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Icon(tone.icon, null, Modifier.size(Size.selectionIcon), tint = tone.tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, style = AppType.titleS, color = tone.tint)
            if (message.isNotBlank()) Text(message, style = AppType.body, color = AppColors.textSecondary)
            if (actionLabel != null && onAction != null) AppTextButton(actionLabel, onClick = onAction)
        }
    }
}

/** Inline list or pane status; never replaces already loaded content. */
enum class AppInlineLayout { LEADING, CENTER, SHEET }
@Composable
fun AppInlineStatus(
    message: String, modifier: Modifier = Modifier, layout: AppInlineLayout = AppInlineLayout.CENTER,
    loading: Boolean = false, actionLabel: String? = null, onAction: (() -> Unit)? = null,
    details: (@Composable () -> Unit)? = null,
) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    if (layout == AppInlineLayout.SHEET) {
        Row(modifier.fillMaxWidth().padding(horizontal = SheetMetrics.contentPadding, vertical = Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
            if (loading) AppProgress(Modifier.size(Size.switchThumb))
            Text(message, Modifier.weight(1f), style = AppType.bodyS, color = textColor)
        }
        return
    }
    val centered = layout == AppInlineLayout.CENTER
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        if (loading) AppProgress()
        if (message.isNotBlank()) Text(message, style = AppType.body, color = textColor,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start)
        details?.invoke()
        if (actionLabel != null && onAction != null) AppOutlineButton(actionLabel, onAction)
    }
}

/** Compact notice/source/status label. Use the tone only for meaningful status. */
@Composable
fun AppBadge(label: String, modifier: Modifier = Modifier, tone: AppFeedbackTone = AppFeedbackTone.INFO,
    icon: ImageVector? = null, loading: Boolean = false,
    containerColor: Color = AppColors.bgRaised, contentColor: Color = tone.tint) {
    Surface(modifier, shape = Radius.full, color = containerColor, contentColor = contentColor, tonalElevation = 0.dp) {
        Row(Modifier.padding(horizontal = Space.m, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            if (loading) AppProgress(Modifier.size(Size.switchThumb), color = contentColor)
            else if (icon != null) Icon(icon, null, Modifier.size(Size.switchThumb))
            Text(label, style = AppType.label)
        }
    }
}

/** Small circular artwork marker, not an interactive button. */
@Composable
fun AppIconBadge(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Surface(color = color, shape = Radius.full, modifier = modifier.padding(Space.xs), tonalElevation = 0.dp) {
        Icon(icon, null, Modifier.padding(Space.xs).size(Size.searchIcon))
    }
}

/** A retry footer uses the same target regardless of the paged feature. */
@Composable
fun AppRetryRow(label: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(Space.l), contentAlignment = Alignment.Center) {
        AppOutlineButton(label, onRetry)
    }
}
