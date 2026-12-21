@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.ema.musicprototype.catalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.AppSnackbarHost
import dev.ema.musicprototype.ui.LocalSnackbarHost
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*
import kotlinx.coroutines.launch

class CatalogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CandyUiCatalog() }
    }
}

@Composable
fun CandyUiCatalog(layout: WindowLayout = currentWindowLayout()) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Foundations") }
    var sheet by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(.4f) }
    var clicks by remember { mutableIntStateOf(0) }
    var choice by remember { mutableStateOf("Audio") }
    var input by remember { mutableStateOf("") }
    val searchInput = rememberTextFieldState()
    MusicTheme {
        CompositionLocalProvider(
            LocalWindowLayout provides layout,
            LocalSnackbarHost provides snackbar,
            LocalContentColor provides AppColors.textPrimary,
        ) {
            Box(Modifier.fillMaxSize().background(AppColors.bgBase).windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = layout.margin), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Spacer(Modifier.height(Space.s))
                    Text("Candy UI", style = AppType.display, color = AppColors.textPrimary)
                    Text("Native component catalog · v1", style = AppType.bodyS, color = AppColors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        listOf("Foundations", "Controls", "Surfaces", "Templates", "Ambient").forEach { name ->
                            AppChip(name, section == name, { section = name })
                        }
                    }
                    key(section) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                            when (section) {
                                "Foundations" -> Foundations()
                                "Controls" -> {
                                    Heading("Button / IconButton")
                                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                        AppButton("Primary", { clicks++ }, modifier = Modifier.weight(1f))
                                        AppOutlineButton("Outline", { clicks++ }, modifier = Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                        AppButton("Disabled", {}, enabled = false, modifier = Modifier.weight(1f).testTag("catalog-disabled-button"))
                                        AppButton("Busy", {}, busy = true, modifier = Modifier.weight(1f))
                                    }
                                    AppTextButton("Text action", onClick = { clicks++ })
                                    Text("Clicks: ${clicks}", style = AppType.bodyS, color = AppColors.textSecondary)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                        AppIconButton(AppIcons.Heart, "Favorite", { clicks++ })
                                        AppIconButton(AppIcons.Download, "Disabled download", {}, enabled = false)
                                        AppFilledIconButton(AppIcons.PlayFilled, "Detail play", { clicks++ })
                                        AppTransportPlayButton(AppIcons.PlayFilled, "Transport play", { clicks++ })
                                    }
                                    Heading("Switch / Chip")
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.l)) {
                                        AppSwitch(checked, { checked = it }, modifier = Modifier.testTag("catalog-switch"))
                                        AppSwitch(false, {}, enabled = false)
                                        AppChip("Selected", selected, { selected = !selected })
                                        AppChip("Disabled", false, {}, enabled = false, modifier = Modifier.testTag("catalog-disabled-chip"))
                                    }
                                    Heading("Playhead / Progress")
                                    Playhead(fraction, { fraction = it }, {}, modifier = Modifier.testTag("catalog-playhead"))
                                    Text("${(fraction * 100).toInt()}%", style = AppType.bodyS, color = AppColors.textSecondary)
                                    AppProgress()
                                    Heading("Text fields")
                                    AppTextField(input, { input = it }, "Playlist name", modifier = Modifier.testTag("catalog-text-field"))
                                    AppSearchField(searchInput, "Search", "Clear", searchInput.text.isNotEmpty(),
                                        { searchInput.edit { replace(0, length, "") } }, {}, modifier = Modifier.testTag("catalog-search-field"))
                                }
                                "Templates" -> TemplateCatalog()
                                "Ambient" -> AmbientCatalog()
                                else -> {
                                    Heading("ListRow")
                                    AppListRow(onClick = { selected = !selected }, selected = selected,
                                        leadingContent = { Icon(AppIcons.Music, null, tint = AppColors.textPrimary) },
                                        supportingContent = { Text("Selectable / 64dp", color = AppColors.textSecondary) },
                                        trailingContent = { Icon(AppIcons.ChevronRight, null, tint = AppColors.textPrimary) }) { Text("Track title", color = AppColors.textPrimary) }
                                    AppListRow(enabled = false, onClick = {}, leadingContent = { Icon(AppIcons.Music, null) }) { Text("Disabled row", color = AppColors.textTertiary) }
                                    Heading("Overlays")
                                    AppButton("Open sheet", { sheet = true }, modifier = Modifier.fillMaxWidth())
                                    AppOutlineButton("Open dialog", { dialog = true }, modifier = Modifier.fillMaxWidth())
                                    Box {
                                        AppTextButton("Open menu", onClick = { menu = true })
                                        AppMenu(menu, { menu = false }) {
                                            AppMenuItem(text = { Text("Play next") }, onClick = { menu = false; clicks++ },
                                                leadingIcon = { Icon(AppIcons.ListStart, null) })
                                            AppMenuItem(text = { Text("Unavailable") }, onClick = {}, enabled = false)
                                        }
                                    }
                                    AppOutlineButton("Show snackbar", { scope.launch { snackbar.showSnackbar("Action completed") } }, modifier = Modifier.fillMaxWidth())
                                    Heading("Navigation")
                                    Row(Modifier.fillMaxWidth()) {
                                        AppNavigationItem("Home", AppIcons.Home, !selected, { selected = false }, modifier = Modifier.weight(1f))
                                        AppNavigationItem("Library", AppIcons.Library, selected, { selected = true }, modifier = Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                        AppNavigationItem("Home", AppIcons.Home, !selected, { selected = false }, rail = true)
                                        AppNavigationItem("Library", AppIcons.Library, selected, { selected = true }, rail = true)
                                    }
                                    Heading("Status")
                                    Box(Modifier.height(180.dp).fillMaxWidth()) {
                                        AppStatusView(AppIcons.SearchX, "No results", "Try another query")
                                    }
                                    Box(Modifier.height(220.dp).fillMaxWidth()) {
                                        AppStatusView(AppIcons.CircleAlert, "Could not load", "Check your connection") {
                                            AppOutlineButton("Retry", { clicks++ })
                                        }
                                    }
                                    Heading("Loading")
                                    Box(Modifier.height(192.dp).fillMaxWidth()) { AppLoadingList("Still loading") }
                                }
                            }
                            Spacer(Modifier.height(Space.xxxl))
                        }
                    }
                }
                AppSnackbarHost(Modifier.align(Alignment.BottomCenter))
                if (sheet) AppActionSheet({ sheet = false }, contentInset = 0.dp) { closing, dismiss ->
                    AppSheetMediaHeader("Sample track", "Sample artist") {
                        Box(Modifier.size(Size.rowArt).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.s)).background(AppColors.bgRaised),
                            contentAlignment = Alignment.Center) { Icon(AppIcons.Music, null, tint = AppColors.textSecondary) }
                    }
                    AppSheetActionRow("Video quality", AppIcons.Monitor, enabled = !closing, trailingIcon = AppIcons.ChevronRight) {}
                    AppSheetActionRow("Play next", AppIcons.ListStart, enabled = !closing) { dismiss { clicks++ } }
                    AppSheetActionRow("Unavailable", AppIcons.Share, enabled = false) {}
                    AppSheetSwitchRow("Show lyrics", checked, !closing) { checked = it }
                    AppSheetChoiceRow("Audio", choice == "Audio") { choice = "Audio" }
                    AppSheetChoiceRow("Video", choice == "Video") { choice = "Video" }
                }
                if (dialog) AppDialog({ dialog = false },
                    title = { Text("Confirm action") }, text = { Text("This is a native Candy dialog.") },
                    confirmButton = { AppTextButton("Confirm", onClick = { dialog = false; clicks++ }) },
                    dismissButton = { AppTextButton("Cancel", onClick = { dialog = false }) })
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = AppType.titleM, color = AppColors.textPrimary)
}

@Composable
private fun Foundations() {
    Heading("Color")
    listOf("bgBase" to AppColors.bgBase, "bgRaised" to AppColors.bgRaised, "bgOverlay" to AppColors.bgOverlay,
        "lineSubtle" to AppColors.lineSubtle, "lineStrong" to AppColors.lineStrong, "textPrimary" to AppColors.textPrimary,
        "textSecondary" to AppColors.textSecondary, "textTertiary" to AppColors.textTertiary,
        "accent" to AppColors.accent, "accentMuted" to AppColors.accentMuted,
        "statusError" to AppColors.statusError, "statusWarning" to AppColors.statusWarning).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            pair.forEach { (name, color) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Box(Modifier.fillMaxWidth().height(Space.xxl).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.m)).background(color))
                    Text(name, style = AppType.label, color = AppColors.textSecondary)
                }
            }
        }
    }
    Heading("Type")
    listOf("Display" to AppType.display, "Title L" to AppType.titleL, "Title M" to AppType.titleM, "Title S" to AppType.titleS,
        "Body" to AppType.body, "Body S" to AppType.bodyS, "Label" to AppType.label).forEach { (label, style) ->
        Text(label, style = style, color = AppColors.textPrimary)
    }
    Heading("Space / Radius / Motion")
    Text("4 · 8 · 12 · 16 · 24 · 32 · 48 dp", style = AppType.body, color = AppColors.textSecondary)
    Text("Press 100 · Short 200 · Medium 300 · Color 400 · Lyrics 450 ms", style = AppType.bodyS, color = AppColors.textSecondary)
    Heading("Icons")
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        listOf(AppIcons.Home, AppIcons.Search, AppIcons.Library, AppIcons.ListStart, AppIcons.ListEnd, AppIcons.Lyrics).forEach {
            Icon(it, null, tint = AppColors.textPrimary, modifier = Modifier.size(Size.icon))
        }
    }
}
