package dev.ema.musicprototype.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.AppSnackbarKind
import dev.ema.musicprototype.ui.LocalSnackbarHost
import dev.ema.musicprototype.ui.showAppSnackbar
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*
import kotlinx.coroutines.launch

/** Live templates use exactly the same public APIs as the app. All data here is local sample data. */
@Composable
internal fun TemplateCatalog() {
    var dialog by remember { mutableStateOf<AppDialogKind?>(null) }
    var inputDialog by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var sheetPage by remember { mutableStateOf("root") }
    var choice by remember { mutableStateOf("Audio") }
    var input by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("None") }
    val snacks = LocalSnackbarHost.current
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        TemplateHeading("Dialog")
        AppDialogKind.entries.forEach { kind ->
            AppOutlineButton(kind.name.lowercase().replaceFirstChar { it.uppercase() } + " dialog", { dialog = kind }, modifier = Modifier.fillMaxWidth())
        }
        AppOutlineButton("Input dialog", { input = ""; inputDialog = true }, modifier = Modifier.fillMaxWidth())
        AppOutlineButton("Full-screen dialog", { fullscreen = true }, modifier = Modifier.fillMaxWidth())
        TemplateHeading("Sheet")
        listOf("Menu", "Selection", "Form", "Expanded", "Stack").forEach { name ->
            AppOutlineButton("$name sheet", { sheetPage = "root"; input = ""; sheet = name }, modifier = Modifier.fillMaxWidth())
        }
        Text("Choice: $choice / Result: $result", style = AppType.bodyS, color = AppColors.textSecondary)
        TemplateHeading("Alert")
        AppFeedbackTone.entries.forEach { tone ->
            AppAlert(tone.name.lowercase().replaceFirstChar { it.uppercase() }, "Reusable feedback with the same spacing and typography.",
                tone, actionLabel = if (tone == AppFeedbackTone.ERROR) "Retry sample" else null,
                onAction = if (tone == AppFeedbackTone.ERROR) ({ result = "Retried" }) else null)
        }
        TemplateHeading("Full-page status")
        AppStatusKind.entries.forEach { kind ->
            Box(Modifier.height(220.dp).fillMaxWidth()) {
                AppStatus(kind, kind.name.replace('_', ' '), "This is a sample state.",
                    actionLabel = if (kind == AppStatusKind.RESTRICTED) null else if (kind == AppStatusKind.SIGN_IN) "Sign in sample" else "Retry sample",
                    onAction = if (kind == AppStatusKind.RESTRICTED) null else ({ result = kind.name }),
                    primaryAction = kind == AppStatusKind.SIGN_IN)
            }
        }
        TemplateHeading("Inline states and progress")
        AppInlineStatus("Loading", loading = true)
        AppInlineStatus("Could not load the next page", layout = AppInlineLayout.LEADING,
            actionLabel = "Retry sample", onAction = { result = "Retried" })
        AppInlineStatus("No content yet")
        AppRetryRow("Retry page", { result = "Page retried" })
        AppLinearProgress(.65f)
        TemplateHeading("Snackbar")
        AppSnackbarKind.entries.forEach { kind ->
            AppOutlineButton(kind.name.lowercase().replaceFirstChar { it.uppercase() } + " snackbar", {
                scope.launch {
                    val action = when (kind) {
                        AppSnackbarKind.UNDO -> "Undo sample"
                        AppSnackbarKind.RETRY -> "Retry sample"
                        else -> null
                    }
                    snacks.currentSnackbarData?.dismiss()
                    val response = snacks.showAppSnackbar("Sample ${kind.name.lowercase()}", kind, actionLabel = action)
                    result = response.name
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        AppOutlineButton("Inverse snackbar", {
            scope.launch { snacks.currentSnackbarData?.dismiss(); snacks.showAppSnackbar("Sample on-sheet feedback", inverse = true) }
        }, modifier = Modifier.fillMaxWidth())
        TemplateHeading("Input states")
        AppTextField(input, { input = it }, "Editable name", modifier = Modifier.testTag("template-input"))
        AppTextField("", {}, "Disabled field", enabled = false)
        AppTextField("Invalid name", {}, "Name", error = "Please enter a valid name")
        TemplateHeading("Badge / Card / Tooltip")
        AppFeedbackTone.entries.forEach { AppBadge(it.name, tone = it, icon = AppIcons.Info) }
        AppBadge("Loading", loading = true)
        AppCard(selected = selected, onClick = { selected = !selected }) {
            Text(if (selected) "Selected card" else "Selectable card", style = AppType.titleS)
            Text("Tap to change selection", style = AppType.bodyS, color = AppColors.textSecondary)
        }
        AppCard(enabled = false, onClick = {}) { Text("Disabled card") }
        AppTooltip("Long press for help") {
            AppIconButton(AppIcons.Info, "Help example", { result = "Help" })
        }
    }
    dialog?.let { kind ->
        AppMessageDialog(kind.name.replaceFirstChar { it.uppercase() }, "A sample dialog. The action belongs to the caller.",
            if (kind == AppDialogKind.DESTRUCTIVE) "Delete sample" else if (kind == AppDialogKind.ERROR) "Retry sample" else "Confirm sample",
            onConfirm = { result = kind.name; dialog = null }, onDismissRequest = { dialog = null },
            cancelLabel = if (kind == AppDialogKind.NOTICE) null else "Cancel sample", kind = kind)
    }
    if (inputDialog) AppInputDialog("Input dialog", "Enter a sample name.", input, { input = it },
        "Name", "Save sample", "Cancel sample", onConfirm = { result = input; inputDialog = false },
        onDismissRequest = { inputDialog = false }, error = if (input.length > 20) "Name is too long" else null,
        confirmEnabled = input.isNotBlank())
    if (fullscreen) AppFullScreenDialog("Full-screen dialog", "Close sample", "Done sample", { fullscreen = false }) {
        Text("The feature supplies the content.", modifier = Modifier.padding(Space.l), style = AppType.body)
    }
    when (sheet) {
        "Menu" -> AppActionSheet({ sheet = "" }, contentInset = 0.dp) { closing, dismiss ->
            AppSheetHeading("Menu sheet")
            AppSheetActionRow("Sample action", AppIcons.Check, enabled = !closing) { dismiss { result = "Action" } }
        }
        "Selection" -> AppSheetSelection("Selection sheet", listOf("Audio" to "Audio sample", "Video" to "Video sample"),
            choice, { choice = it }, { sheet = "" })
        "Form", "Expanded" -> AppSheetForm("Form sheet", { sheet = "" }, "Submit sample", input.isNotBlank(),
            { result = input; sheet = "" }, height = if (sheet == "Expanded") AppSheetHeight.EXPANDED else AppSheetHeight.CONTENT) {
            AppTextField(input, { input = it }, "Sample name")
        }
        "Stack" -> AppSheetStack(sheetPage, "root", { sheetPage = it }, { sheet = "" },
            wide = LocalWindowLayout.current.fullFramePlayer, tagPrefix = "catalog-stack", backLabel = "Back sample", title = { "Settings sample" }) { page, dismiss ->
            if (page == "root") AppSheetActionRow("Open settings", AppIcons.Settings, trailingIcon = AppIcons.ChevronRight) { sheetPage = "settings" }
            else AppSheetActionRow("Done sample", AppIcons.Check) { dismiss { result = "Stack" } }
        }
    }
}

@Composable
private fun TemplateHeading(text: String) {
    Text(text, style = AppType.titleM, color = AppColors.textPrimary)
}
