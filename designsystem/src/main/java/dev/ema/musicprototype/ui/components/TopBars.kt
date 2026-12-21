@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.Size

/** A tab root's large title that collapses as the page scrolls. */
@Composable
fun RootTopBar(title: String, scrollBehavior: TopAppBarScrollBehavior, actions: @Composable () -> Unit = {}) =
    AppLargeTopBar(title, scrollBehavior, actions = actions)

/** Collapsing title with optional back control. */
@Composable
fun AppLargeTopBar(title: String, scrollBehavior: TopAppBarScrollBehavior,
    backLabel: String? = null, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    LargeTopAppBar(
        navigationIcon = { if (backLabel != null && onBack != null) AppIconButton(AppIcons.ArrowLeft, backLabel, onBack) },
        title = { Text(title, style = AppType.display, modifier = Modifier.semantics { heading() }) },
        actions = { actions() },
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = AppColors.bgBase,
            scrolledContainerColor = AppColors.bgBase,
        ),
    )
}

/** Back, and the page title once the header has scrolled away. */
@Composable
fun AppDetailTopBar(
    title: String, showTitle: Boolean, backLabel: String, onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    overContent: Boolean = false, actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        // Over a page's own header image the bar stays clear until content scrolls under it.
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = if (overContent) Color.Transparent else AppColors.bgBase,
            scrolledContainerColor = AppColors.bgBase,
        ),
        title = {
            AnimatedVisibility(showTitle, enter = fadeIn(), exit = fadeOut()) {
                Text(title, style = AppType.titleS, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            AppIconButton(AppIcons.ArrowLeft, backLabel, onBack)
        },
        actions = { actions() },
        scrollBehavior = scrollBehavior,
    )
}

/** Shelf heading; when it leads somewhere, a button at the end opens it. */
@Composable
fun AppShelfHeader(title: String, modifier: Modifier = Modifier, actionLabel: String? = null,
    actionDescription: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Size.touch)
            .padding(start = pageMargin, end = pageMargin - Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = AppType.titleM, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() })
        if (actionLabel != null && onAction != null) AppTextButton(
            actionLabel, onClick = onAction,
            modifier = if (actionDescription != null) Modifier.description(actionDescription) else Modifier,
        )
    }
}
