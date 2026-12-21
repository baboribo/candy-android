package dev.ema.musicprototype.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.ema.musicprototype.ui.theme.AppColors

val LocalSnackbarHost = staticCompositionLocalOf { SnackbarHostState() }

enum class AppSnackbarKind { NORMAL, SUCCESS, ERROR, UNDO, RETRY }

private data class AppSnackbarVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val duration: SnackbarDuration,
    override val withDismissAction: Boolean,
    val kind: AppSnackbarKind,
    val inverse: Boolean,
) : SnackbarVisuals

/** The action result is returned to the feature, which owns undo/retry. */
suspend fun SnackbarHostState.showAppSnackbar(
    message: String, kind: AppSnackbarKind = AppSnackbarKind.NORMAL,
    actionLabel: String? = null, duration: SnackbarDuration = SnackbarDuration.Short,
    inverse: Boolean = false, withDismissAction: Boolean = false,
): SnackbarResult = showSnackbar(AppSnackbarVisuals(message, actionLabel, duration, withDismissAction, kind, inverse))

/** Normal page feedback is dark. An on-sheet inverse variant remains available for Phase 4. */
@Composable
fun AppSnackbarHost(modifier: Modifier = Modifier) {
    SnackbarHost(LocalSnackbarHost.current, modifier) { data ->
        val visual = data.visuals as? AppSnackbarVisuals
        val inverse = visual?.inverse == true
        val content = if (inverse) AppColors.bgBase else if (visual?.kind == AppSnackbarKind.ERROR) AppColors.statusError else AppColors.textPrimary
        val action = if (inverse) AppColors.bgBase else AppColors.textPrimary
        Snackbar(data, containerColor = if (inverse) AppColors.accent else AppColors.bgOverlay,
            contentColor = content, actionColor = action, actionContentColor = action)
    }
}
