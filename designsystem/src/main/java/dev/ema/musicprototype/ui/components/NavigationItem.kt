package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import dev.ema.musicprototype.ui.theme.*

/** Feature owns the destination. This primitive owns the selected/idle chrome. */
@Composable
fun AppNavigationItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier, rail: Boolean = false) {
    val tint = if (selected) AppColors.textPrimary else AppColors.textSecondary
    val shape = RoundedCornerShape(Radius.l)
    val size = if (rail) Modifier.size(Size.navRailWidth, Size.navRailItem) else Modifier.height(Size.navBottom)
    Column(modifier.then(size).then(if (rail) Modifier.clip(shape).background(if (selected) AppColors.bgRaised else Color.Transparent) else Modifier)
        .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (rail) Space.xs else Size.navLabelGap, Alignment.CenterVertically)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(Size.icon))
        Text(label, style = AppType.label, color = tint)
    }
}
