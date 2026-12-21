package dev.ema.musicprototype.ui.components

import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.ProvideTextStyle
import dev.ema.musicprototype.ui.theme.AppType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogWindowProvider
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Space

private val OverlayShape = RoundedCornerShape(Radius.xl)
object DialogMetrics {
    val maxWidth = 360.dp
    val screenInset = Space.xl
}
/** Canonical sheet metrics: the page margin is not the sheet margin. */
object SheetMetrics {
    val contentPadding = Space.xl
    val wideWidth = 440.dp
    val wideBottomGap = Space.xl
    val gripHeight = Space.xl
    const val maxHeightFraction = 0.86f
}

/** Native dialog frame; every variant uses the same stable width, spacing and action row.
 *  The body may scroll under the IME; no feature has to duplicate Material dialog layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
) {
    val available = LocalConfiguration.current.screenWidthDp.dp - DialogMetrics.screenInset * 2
    val width = available.coerceAtLeast(1.dp).coerceAtMost(DialogMetrics.maxWidth)
    Dialog(onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.width(width), shape = OverlayShape, color = AppColors.bgOverlay,
            contentColor = AppColors.textPrimary, tonalElevation = 0.dp, shadowElevation = 0.dp) {
            Column(Modifier.fillMaxWidth().padding(start = Space.xl, end = Space.xl, top = Space.xl, bottom = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.l)) {
                CompositionLocalProvider(LocalContentColor provides AppColors.textPrimary) {
                    ProvideTextStyle(AppType.titleM) { title() }
                }
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    CompositionLocalProvider(LocalContentColor provides AppColors.textSecondary) {
                        ProvideTextStyle(AppType.body) { text() }
                    }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/** Content wraps normally; EXPANDED uses the existing 86% height ceiling.
 * Phase 4's partially expanded save sheet remains a separate feature decision. */
enum class AppSheetHeight { CONTENT, EXPANDED }

/** A simple sheet with the same shell, grip, gestures and content inset as staged sheets. */
@Composable
fun AppSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppActionSheet(onDismissRequest) { _, _ -> content() }
}

/** Action sheets can finish their native hide transition before navigating or invoking an action. */
@Composable
fun AppActionSheet(
    onDismissRequest: () -> Unit,
    contentInset: Dp = SheetMetrics.contentPadding,
    tagPrefix: String = "app-sheet",
    height: AppSheetHeight = AppSheetHeight.CONTENT,
    content: @Composable ColumnScope.(closing: Boolean, dismiss: (() -> Unit) -> Unit) -> Unit,
) {
    AppSheetSurface(onDismissRequest, wide = LocalWindowLayout.current.fullFramePlayer, tagPrefix = tagPrefix, height = height) { closing, dismiss ->
        Column(Modifier.fillMaxWidth().weight(1f, fill = false)
            .verticalScroll(rememberScrollState()).padding(horizontal = contentInset)
            .testTag("$tagPrefix-content")) {
            content(closing, dismiss)
        }
    }
}

/** Shared native modal shell. Content owns its layout; shell owns all window and motion rules. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheetSurface(
    onDismissRequest: () -> Unit,
    wide: Boolean,
    tagPrefix: String,
    onBack: (() -> Boolean)? = null,
    height: AppSheetHeight = AppSheetHeight.CONTENT,
    content: @Composable ColumnScope.(closing: Boolean, dismiss: (() -> Unit) -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val latestClose by rememberUpdatedState(onDismissRequest)
    val latestBack by rememberUpdatedState(onBack)
    var closing by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun finish() {
        if (finished) return
        finished = true
        val action = pendingAction
        pendingAction = null
        latestClose()
        action?.invoke()
    }
    fun requestDismiss(after: () -> Unit = {}) {
        if (closing || finished) return
        closing = true
        pendingAction = after
        scope.launch {
            try {
                state.hide()
                if (!state.isVisible) finish()
            } finally {
                if (!finished) {
                    closing = false
                    pendingAction = null
                }
            }
        }
    }
    fun back() {
        if (closing || finished) return
        if (latestBack?.invoke() != true) requestDismiss()
    }
    BackHandler { back() }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * SheetMetrics.maxHeightFraction
    ModalBottomSheet(
        onDismissRequest = ::finish,
        sheetState = state,
        sheetMaxWidth = if (wide) SheetMetrics.wideWidth else Dp.Unspecified,
        sheetGesturesEnabled = !closing,
        containerColor = Color.Transparent,
        contentColor = AppColors.textPrimary,
        scrimColor = AppColors.scrim,
        shape = RoundedCornerShape(0.dp),
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets.safeDrawing },
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = false,
            shouldDismissOnClickOutside = !closing,
        ),
    ) {
        SheetWindowBackHandler { back() }
        Surface(
            modifier = Modifier.fillMaxWidth().then(if (height == AppSheetHeight.EXPANDED) Modifier.height(maxHeight)
                else Modifier.heightIn(max = maxHeight)).testTag(tagPrefix)
                .semantics { dismiss { requestDismiss(); true } },
            shape = if (wide) RoundedCornerShape(Radius.xl) else RoundedCornerShape(topStart = Radius.xl, topEnd = Radius.xl),
            color = AppColors.bgOverlay, contentColor = AppColors.textPrimary,
            tonalElevation = 0.dp, shadowElevation = 0.dp,
        ) {
            Column(Modifier.padding(bottom = SheetMetrics.contentPadding)) {
                Box(
                    Modifier.fillMaxWidth().padding(top = Space.s).height(SheetMetrics.gripHeight)
                        .testTag(if (tagPrefix == "player-menu-sheet") "player-menu-grip" else "$tagPrefix-grip"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(Space.xxl, Space.xs).background(AppColors.accentMuted, Radius.full))
                }
                content(closing, ::requestDismiss)
            }
        }
        if (wide) {
            Spacer(Modifier.fillMaxWidth().height(SheetMetrics.wideBottomGap).clickable(
                indication = null, interactionSource = null, onClick = { requestDismiss() },
            ))
        }
    }
}

/**
 * The Material3 modal owns its own ComponentDialog dispatcher. Resolve that owner
 * from the actual dialog window, rather than the player's inherited activity.
 * Avoid replacing Window.Callback: AndroidX owns platform Back registration.
 */
@Composable
private fun SheetWindowBackHandler(onBack: () -> Unit) {
    val view = LocalView.current
    val window = generateSequence(view) { it.parent as? View }
        .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
    val owner = window?.callback as? OnBackPressedDispatcherOwner
        ?: view.findViewTreeOnBackPressedDispatcherOwner()
    val latestBack by rememberUpdatedState(onBack)
    DisposableEffect(owner) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = latestBack()
        }
        owner?.onBackPressedDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }
}

