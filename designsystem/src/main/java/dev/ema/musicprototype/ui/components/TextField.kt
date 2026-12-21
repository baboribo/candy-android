package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.error as semanticsError
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*

/** Compact single-line input master. Caller owns value, validation and submission. */
@Composable
fun AppTextField(value: String, onValueChange: (String) -> Unit, placeholder: String,
    modifier: Modifier = Modifier, enabled: Boolean = true, compact: Boolean = true,
    error: String? = null, supportingText: String? = null) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(if (compact) Radius.s else Radius.m)
    val edge = when {
        !enabled -> AppColors.lineSubtle
        error != null -> AppColors.statusError
        focused -> AppColors.textSecondary
        value.isNotEmpty() -> AppColors.lineSubtle
        else -> Color.Transparent
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    BasicTextField(value = value, onValueChange = onValueChange, enabled = enabled,
        singleLine = true, textStyle = AppType.body.copy(color = if (enabled) AppColors.textPrimary else AppColors.textTertiary),
        cursorBrush = SolidColor(AppColors.textPrimary), modifier = modifier.onFocusChanged { focused = it.isFocused }
            .then(if (error != null) Modifier.semantics { semanticsError(error) } else Modifier),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = if (compact) Size.field else Size.touch)
                .clip(shape).background(AppColors.bgRaised).border(1.dp, edge, shape).padding(horizontal = Space.m),
                contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = AppType.body, color = if (enabled) AppColors.textSecondary else AppColors.textTertiary)
                inner()
            }
        })
        (error ?: supportingText)?.let { Text(it, style = AppType.bodyS, color = if (error != null) AppColors.statusError else AppColors.textSecondary,
            modifier = Modifier.padding(horizontal = Space.m)) }
    }
}

/** Stateful search input; native text editing and IME behavior remain with Compose. */
@Composable
fun AppSearchField(state: TextFieldState, placeholder: String, clearLabel: String,
    showClear: Boolean, onClear: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, error: String? = null) {
    val shape = RoundedCornerShape(Radius.m)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    BasicTextField(state = state, enabled = enabled, modifier = modifier
            .then(if (error != null) Modifier.semantics { semanticsError(error) } else Modifier),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { onSearch() },
        textStyle = AppType.body.copy(color = if (enabled) AppColors.textPrimary else AppColors.textTertiary),
        cursorBrush = SolidColor(AppColors.textPrimary),
        decorator = { inner ->
            Row(Modifier.fillMaxWidth().heightIn(min = Size.touch).clip(shape).background(AppColors.bgRaised)
                .border(1.dp, if (error != null && enabled) AppColors.statusError else AppColors.lineSubtle, shape)
                .padding(start = Space.m, end = if (showClear) 0.dp else Space.m),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Icon(AppIcons.Search, null, tint = AppColors.textSecondary, modifier = Modifier.size(Size.searchIcon))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) Text(placeholder, style = AppType.body, color = AppColors.textSecondary)
                    inner()
                }
                if (showClear) AppIconButton(AppIcons.X, clearLabel, onClear, enabled = enabled, iconSize = Size.searchClearIcon)
            }
        })
        if (error != null) Text(error, style = AppType.bodyS, color = AppColors.statusError,
            modifier = Modifier.padding(horizontal = Space.m))
    }
}
