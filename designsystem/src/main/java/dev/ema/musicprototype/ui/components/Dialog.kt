package dev.ema.musicprototype.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*

/** The caller owns the action and data. Error does not imply a retry is available. */
enum class AppDialogKind { NOTICE, CONFIRM, DESTRUCTIVE, ERROR }

@Composable
fun AppMessageDialog(
    title: String, message: String, confirmLabel: String,
    onConfirm: () -> Unit, onDismissRequest: () -> Unit,
    cancelLabel: String? = null, kind: AppDialogKind = AppDialogKind.NOTICE,
    confirmEnabled: Boolean = true,
) {
    AppDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            AppTextButton(confirmLabel, enabled = confirmEnabled, style = AppType.body,
                color = if (kind == AppDialogKind.DESTRUCTIVE) AppColors.statusError else AppColors.textPrimary,
                onClick = onConfirm)
        },
        dismissButton = cancelLabel?.let { label ->
            { AppTextButton(label, color = AppColors.textSecondary, style = AppType.body, onClick = onDismissRequest) }
        },
    )
}

/** Controlled input. Validation and submission always remain with the calling feature. */
@Composable
fun AppInputDialog(
    title: String, message: String, value: String, onValueChange: (String) -> Unit,
    placeholder: String, confirmLabel: String, cancelLabel: String,
    onConfirm: () -> Unit, onDismissRequest: () -> Unit,
    error: String? = null, confirmEnabled: Boolean = true, busy: Boolean = false,
) {
    AppDialog(onDismissRequest,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                if (message.isNotBlank()) Text(message)
                AppTextField(value, onValueChange, placeholder, enabled = !busy, error = error)
            }
        },
        confirmButton = {
            AppTextButton(confirmLabel, enabled = confirmEnabled && !busy && error == null,
                style = AppType.body, onClick = onConfirm)
        },
        dismissButton = { AppTextButton(cancelLabel, color = AppColors.textSecondary,
            style = AppType.body, onClick = onDismissRequest) },
    )
}

/** Full-screen modal chrome for native content or a platform view. The feature owns Back policy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppFullScreenDialog(
    title: String, closeLabel: String, doneLabel: String, onDismissRequest: () -> Unit,
    onBackRequest: () -> Unit = onDismissRequest,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = onBackRequest)
        Surface(Modifier.fillMaxSize(), color = AppColors.bgBase, contentColor = AppColors.textPrimary) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                TopAppBar(title = { Text(title) },
                    navigationIcon = { AppIconButton(AppIcons.X, closeLabel, onDismissRequest) },
                    actions = { AppTextButton(doneLabel, onClick = onDismissRequest) },
                    windowInsets = WindowInsets(0.dp))
                content()
            }
        }
    }
}
