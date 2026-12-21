@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.ui.navigation.LocalNavigator

@Composable
fun DetailTopBar(title: String, showTitle: Boolean, scrollBehavior: TopAppBarScrollBehavior? = null,
    overContent: Boolean = false, actions: @Composable () -> Unit = {}) {
    val navigator = LocalNavigator.current
    AppDetailTopBar(title, showTitle, stringResource(R.string.back), navigator::back, scrollBehavior, overContent, actions)
}

@Composable
fun ShelfHeader(title: String, route: Route? = null, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    AppShelfHeader(title, modifier, actionLabel = route?.let { stringResource(R.string.see_all_label) },
        actionDescription = route?.let { stringResource(R.string.see_all, title) },
        onAction = route?.let { { navigator.navigate(it) } })
}
