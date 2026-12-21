package dev.ema.musicprototype.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*

@Composable
fun AppSheetHeading(title: String, backLabel: String? = null, onBack: (() -> Unit)? = null,
    enabled: Boolean = true) {
    if (backLabel != null && onBack != null) {
        Row(Modifier.fillMaxWidth().padding(start = SheetMetrics.contentPadding - Space.m,
            end = SheetMetrics.contentPadding, bottom = Space.xs), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            AppIconButton(AppIcons.ChevronLeft, backLabel, onBack, enabled = enabled)
            Text(title, style = AppType.titleM)
        }
    } else {
        Text(title, style = AppType.titleM, modifier = Modifier.fillMaxWidth()
            .padding(horizontal = SheetMetrics.contentPadding, vertical = Space.s))
    }
}

/** Staged native sheet: the caller owns page identity, the library owns movement and Back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> AppSheetStack(page: T, root: T, navigate: (T) -> Unit, close: () -> Unit,
    wide: Boolean, tagPrefix: String, backLabel: String, title: @Composable (T) -> String,
    content: @Composable (T, (() -> Unit) -> Unit) -> Unit) {
    val offset = with(LocalDensity.current) { Space.xxl.roundToPx() }
    val enabled = animationsEnabled()
    val motion = motionMedium<IntOffset>()
    val fade = motionMedium<Float>()
    AppSheetSurface(onDismissRequest = close, wide = wide, tagPrefix = tagPrefix,
        onBack = { if (page == root) false else { navigate(root); true } }) { closing, dismiss ->
        AnimatedContent(targetState = page, modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            label = "sheetPage", transitionSpec = {
                val direction = if (targetState == root) -1 else 1
                val enter = if (enabled) slideInHorizontally(motion) { direction * offset } + fadeIn(fade) else fadeIn(snap())
                val exit = if (enabled) slideOutHorizontally(motion) { -direction * offset } + fadeOut(fade) else fadeOut(snap())
                (enter togetherWith exit).using(SizeTransform(clip = true, sizeAnimationSpec = { _, _ ->
                    if (enabled) androidx.compose.animation.core.tween(Motion.mediumMs, easing = Motion.easing) else snap()
                }))
            }) { shown ->
            Column(Modifier.fillMaxWidth()) {
                if (shown != root) AppSheetHeading(title(shown), backLabel, { navigate(root) }, enabled = !closing)
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .testTag(if (tagPrefix == "player-menu-sheet") "player-menu-content" else "$tagPrefix-content")) {
                    content(shown, dismiss)
                }
            }
        }
    }
}

/** Choice sheet without inventing a feature-specific save rule. */
@Composable
fun <T> AppSheetSelection(title: String, options: List<Pair<T, String>>, selected: T,
    onSelect: (T) -> Unit, onDismissRequest: () -> Unit) {
    AppActionSheet(onDismissRequest, contentInset = 0.dp) { closing, dismiss ->
        AppSheetHeading(title)
        Column(Modifier.selectableGroup()) {
            options.forEach { (value, label) ->
                AppSheetChoiceRow(label, value == selected) {
                    if (!closing) dismiss { onSelect(value) }
                }
            }
        }
    }
}

/** A generic content/form sheet. Caller controls validation, submit and dismissal. */
@Composable
fun AppSheetForm(title: String, onDismissRequest: () -> Unit, submitLabel: String,
    submitEnabled: Boolean, onSubmit: () -> Unit,
    height: AppSheetHeight = AppSheetHeight.CONTENT,
    content: @Composable ColumnScope.() -> Unit) {
    AppActionSheet(onDismissRequest, contentInset = 0.dp, height = height) { closing, _ ->
        AppSheetHeading(title)
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetMetrics.contentPadding),
            verticalArrangement = Arrangement.spacedBy(Space.m)) {
            content()
            AppButton(submitLabel, onSubmit, enabled = submitEnabled && !closing, modifier = Modifier.fillMaxWidth())
        }
    }
}
