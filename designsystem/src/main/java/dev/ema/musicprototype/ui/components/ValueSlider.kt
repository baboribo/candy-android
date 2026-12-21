package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Space

/** Shared settings control: native range semantics and Candy's existing mono tokens. */
@Composable
fun AppValueSlider(title: String,summary: String,valueLabel: String,value: Float,range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float)->Unit,modifier: Modifier=Modifier,enabled: Boolean=true) {
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(Space.xs)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.m)) {
            Text(title,style=AppType.body,modifier=Modifier.weight(1f),color=AppColors.textPrimary)
            Text(valueLabel,style=AppType.label,color=AppColors.textSecondary)
        }
        Text(summary,style=AppType.bodyS,color=AppColors.textSecondary)
        Slider(value=value,onValueChange=onValueChange,valueRange=range,enabled=enabled,
            modifier=Modifier.fillMaxWidth().semantics { contentDescription=title },
            colors=SliderDefaults.colors(thumbColor=AppColors.accent,activeTrackColor=AppColors.accent,
                inactiveTrackColor=AppColors.accentMuted))
    }
}
