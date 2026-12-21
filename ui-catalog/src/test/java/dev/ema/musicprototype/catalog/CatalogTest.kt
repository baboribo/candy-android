package dev.ema.musicprototype.catalog

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ema.musicprototype.ui.theme.WindowLayout
import dev.ema.musicprototype.ui.theme.WidthClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h820dp-xhdpi")
class CatalogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun controlsUseRealLibraryState() {
        compose.setContent { CandyUiCatalog(WindowLayout(WidthClass.COMPACT)) }
        compose.onNodeWithText("Controls").performClick()
        compose.onNodeWithText("Primary").performClick()
        compose.onNodeWithText("Clicks: 1").assertExists()
        compose.onNodeWithTag("catalog-disabled-button").assertIsNotEnabled()
        compose.onNodeWithTag("catalog-disabled-chip").assertIsNotEnabled()
        compose.onNodeWithTag("catalog-switch").assertIsOff().performClick().assertIsOn()
        File("build/screenshots").mkdirs()
        compose.onRoot().captureRoboImage("build/screenshots/candy_ui_controls.png")
        compose.onNodeWithTag("catalog-text-field").performScrollTo().performTextInput("Candy")
        compose.onNodeWithTag("catalog-text-field").assertTextContains("Candy")
        compose.onNodeWithTag("catalog-search-field").performScrollTo().performTextInput("Music")
        compose.onNodeWithTag("catalog-search-field").assertTextContains("Music")
        compose.onRoot().captureRoboImage("build/screenshots/candy_ui_inputs.png")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w900dp-h820dp-xhdpi")
    fun wideSheetUsesActualSurfaceAndAction() {
        compose.setContent { CandyUiCatalog(WindowLayout(WidthClass.EXPANDED)) }
        compose.onNodeWithText("Surfaces").performClick()
        compose.onNodeWithText("Open sheet").performClick()
        compose.onNodeWithTag("app-sheet").assertExists().assertWidthIsEqualTo(440.dp)
        compose.onNodeWithText("Unavailable").assertIsNotEnabled()
        compose.onNodeWithText("Show lyrics").performClick()
        compose.onNodeWithText("Show lyrics").assertIsOn()
        File("build/screenshots").mkdirs()
        compose.onNodeWithTag("app-sheet").captureRoboImage("build/screenshots/candy_ui_wide_sheet.png")
        compose.onNodeWithText("Play next").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithTag("app-sheet").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Open dialog").performClick()
        compose.onNodeWithText("Confirm action").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Confirm action").assertDoesNotExist()
    }
}
