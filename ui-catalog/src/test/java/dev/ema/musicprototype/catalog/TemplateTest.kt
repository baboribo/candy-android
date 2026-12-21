package dev.ema.musicprototype.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ema.musicprototype.ui.*
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.theme.*
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w444dp-h701dp-xhdpi")
class TemplateTest {
    @get:Rule val compose = createComposeRule()
    private fun capture(tag: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        File("build/screenshots").mkdirs()
        node.captureRoboImage("build/screenshots/candy_ui_template_$tag.png")
    }

    @Test fun messageDialogConfirmCancelAndErrorHaveRealCallbacks() {
        var shown by mutableStateOf<AppDialogKind?>(AppDialogKind.CONFIRM)
        var confirms = 0
        compose.setContent {
            MusicTheme {
                shown?.let { kind ->
                    AppMessageDialog("Shared dialog", "Sample message", "Confirm action",
                        { confirms++; shown = null }, { shown = null }, cancelLabel = "Cancel action", kind = kind)
                }
            }
        }
        compose.onNodeWithText("Shared dialog").assertIsDisplayed()
        capture("confirm_dialog", compose.onNode(isDialog()))
        compose.onNodeWithText("Cancel action").performClick()
        compose.onNodeWithText("Shared dialog").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, confirms); shown = AppDialogKind.ERROR }
        capture("error_dialog", compose.onNode(isDialog()))
        compose.onNodeWithText("Confirm action").performClick()
        compose.runOnIdle { assertEquals(1, confirms) }
        compose.onNodeWithText("Shared dialog").assertDoesNotExist()
    }

    @Test fun inputValidationDisablesSubmitUntilCallerAcceptsValue() {
        var value by mutableStateOf("")
        var saved: String? by mutableStateOf(null)
        var open by mutableStateOf(false)
        compose.setContent {
            MusicTheme {
                Box(Modifier.fillMaxSize()) {
                    AppButton("Open input", { open = true })
                    if (open) AppInputDialog("Name", "Enter a valid name", value, { value = it },
                        "Name input", "Save", "Cancel", onConfirm = { saved = value; open = false },
                        onDismissRequest = { open = false },
                        error = if (value == "bad") "Invalid value" else null, confirmEnabled = value.isNotBlank())
                }
            }
        }
        compose.onNodeWithText("Open input").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        val input = compose.onNode(hasSetTextAction())
        input.performTextInput("bad")
        compose.onNodeWithText("Invalid value").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        capture("input_error", compose.onNode(isDialog()))
        input.performTextReplacement("Candy")
        compose.onNodeWithText("Invalid value").assertDoesNotExist()
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("Candy", saved) }
        compose.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test fun selectionAndExpandedFormUseNativeSheetAndExplicitSubmit() {
        var screen by mutableStateOf("choice")
        var choice = "a"
        var value by mutableStateOf("")
        var submitted: String? = null
        compose.setContent {
            MusicTheme {
                CompositionLocalProvider(LocalWindowLayout provides WindowLayout(WidthClass.COMPACT)) {
                    if (screen == "choice") AppSheetSelection("Choose", listOf("a" to "Audio", "b" to "Video"), "a",
                        { choice = it }, { screen = "" })
                    if (screen == "form") AppSheetForm("Edit", { screen = "" }, "Submit", value.isNotBlank(),
                        { submitted = value; screen = "" }, AppSheetHeight.EXPANDED) {
                        AppTextField(value, { value = it }, "Name")
                    }
                }
            }
        }
        compose.onNodeWithTag("app-sheet").assertIsDisplayed()
        capture("selection_sheet", compose.onNodeWithTag("app-sheet"))
        compose.onNodeWithText("Video").performClick()
        compose.onNodeWithTag("app-sheet").assertDoesNotExist()
        compose.runOnIdle { assertEquals("b", choice); screen = "form" }
        compose.onNodeWithText("Submit").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("New")
        compose.onNodeWithText("Submit").assertIsEnabled()
        capture("form_sheet", compose.onNodeWithTag("app-sheet"))
        compose.onNodeWithText("Submit").performClick()
        compose.runOnIdle { assertEquals("New", submitted) }
    }

    @Test fun statusRetryAndSnackbarActionReturnToCaller() {
        var retries = 0
        var snackbarResult: SnackbarResult? = null
        val host = SnackbarHostState()
        compose.setContent {
            MusicTheme {
                CompositionLocalProvider(LocalSnackbarHost provides host) {
                    val scope = rememberCoroutineScope()
                    Box(Modifier.fillMaxSize()) {
                        AppStatus(AppStatusKind.OFFLINE, "Offline", "Check connection", actionLabel = "Retry connection",
                            onAction = { retries++; scope.launch {
                                snackbarResult = host.showAppSnackbar("Try again", AppSnackbarKind.RETRY,
                                    actionLabel = "Retry snackbar", duration = androidx.compose.material3.SnackbarDuration.Indefinite)
                            } })
                        AppSnackbarHost(Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                }
            }
        }
        compose.onNodeWithText("Offline").assertIsDisplayed()
        capture("offline")
        compose.onNodeWithText("Retry connection").performClick()
        compose.onNodeWithText("Retry snackbar").assertIsDisplayed()
        capture("retry_snackbar")
        compose.onNodeWithText("Retry snackbar").performClick()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(SnackbarResult.ActionPerformed, snackbarResult)
        }
    }

    @Test fun fullScreenCloseAndCardSelectionAreControlled() {
        var open by mutableStateOf(true)
        var selected by mutableStateOf(false)
        compose.setContent {
            MusicTheme {
                Column {
                    AppCard(modifier = Modifier.testTag("test-card"), selected = selected, onClick = { selected = !selected }) {
                        Text("Select sample")
                    }
                    AppCard(modifier = Modifier.testTag("disabled-card"), enabled = false, onClick = {}) { Text("Disabled card") }
                    if (open) AppFullScreenDialog("Full screen", "Close modal", "Done modal", { open = false }) {
                        Text("Shared content")
                    }
                }
            }
        }
        compose.onNodeWithText("Shared content").assertIsDisplayed()
        capture("full_screen", compose.onNode(isDialog()))
        compose.onNodeWithText("Done modal").performClick()
        compose.onNodeWithText("Shared content").assertDoesNotExist()
        compose.onNodeWithTag("test-card").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithTag("disabled-card").assertIsNotEnabled()
    }
}
