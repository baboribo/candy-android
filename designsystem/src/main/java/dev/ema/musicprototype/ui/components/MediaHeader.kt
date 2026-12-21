package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/** Media identity row. Data and artwork loading are owned by the caller. */
@Composable
fun AppSheetMediaHeader(title: String, subtitle: String, artwork: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Size.row).padding(horizontal = SheetMetrics.contentPadding),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        artwork()
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.titleS, color = AppColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = AppType.bodyS, color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
