package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

@Composable
fun AppLoadingList(slowMessage: String, modifier: Modifier = Modifier) {
    val slow = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(3_000); slow.value = true }
    Column(modifier.fillMaxSize()) {
        if (slow.value) Text(
            slowMessage,
            style = AppType.body,
            color = AppColors.textSecondary,
            modifier = Modifier.padding(horizontal = pageMargin, vertical = Space.m),
        )
        repeat(6) {
            Row(
                Modifier.height(Size.row).padding(horizontal = pageMargin),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(Size.rowArt).clipPlaceholder())
                Column(Modifier.padding(start = Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Box(Modifier.width(160.dp).height(Space.m).clipPlaceholder())
                    Box(Modifier.width(96.dp).height(Space.s).clipPlaceholder())
                }
            }
        }
    }
}

private fun Modifier.clipPlaceholder() = background(AppColors.bgRaised, RoundedCornerShape(Radius.s))

/** Common error or empty surface; business state and action text are provided by callers. */
@Composable
fun AppStatusView(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().background(AppColors.bgBase).padding(Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = AppColors.textSecondary, modifier = Modifier.size(Size.icon))
        Text(title, style = AppType.titleM, color = AppColors.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = AppType.body, color = AppColors.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.size(Space.s))
            action()
        }
    }
}

@Composable
fun EmptyView(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier) =
    AppStatusView(icon, title, message, modifier)

/** Full-page replacement states. The caller maps real domain failures, never the library. */
enum class AppStatusKind { EMPTY, ERROR, OFFLINE, SIGN_IN, RESTRICTED, NOT_FOUND }
@Composable
fun AppStatus(
    kind: AppStatusKind, title: String, message: String, modifier: Modifier = Modifier,
    actionLabel: String? = null, onAction: (() -> Unit)? = null, primaryAction: Boolean = false,
) {
    val icon = when (kind) {
        AppStatusKind.EMPTY, AppStatusKind.NOT_FOUND -> AppIcons.SearchX
        AppStatusKind.SIGN_IN -> AppIcons.UserX
        AppStatusKind.RESTRICTED -> AppIcons.CircleAlert
        AppStatusKind.ERROR, AppStatusKind.OFFLINE -> AppIcons.TriangleAlert
    }
    val action: (@Composable () -> Unit)? = if (actionLabel != null && onAction != null) {
        { if (primaryAction) AppButton(actionLabel, onAction) else AppOutlineButton(actionLabel, onAction) }
    } else null
    AppStatusView(icon, title, message, modifier, action)
}
