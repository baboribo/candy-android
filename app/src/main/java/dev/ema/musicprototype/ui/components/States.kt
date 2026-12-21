@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.LoadFailure
import dev.ema.musicprototype.ui.state.Loader
import dev.ema.musicprototype.ui.state.Phase
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

// What a page shows instead of its content: loading, a failure, nothing yet.

@Composable
fun LoadingView(modifier: Modifier = Modifier) = AppLoadingList(stringResource(R.string.loading_slow), modifier)

@Composable
fun LoadFailureView(title: String, failure: LoadFailure, retry: () -> Unit, modifier: Modifier = Modifier) {
    val account = LocalGraph.current.account
    val signIn = failure.needsSignIn && account.canSignIn
    val kind = when {
        signIn -> AppStatusKind.SIGN_IN
        failure.reason == LoadFailure.Reason.OFFLINE -> AppStatusKind.OFFLINE
        failure.reason == LoadFailure.Reason.NOT_FOUND -> AppStatusKind.NOT_FOUND
        else -> AppStatusKind.ERROR
    }
    AppStatus(kind, if (signIn) stringResource(R.string.sign_in_needed) else title,
        failure.message(), modifier, actionLabel = stringResource(if (signIn) R.string.sign_in else R.string.retry),
        onAction = if (signIn) account::presentSignIn else retry, primaryAction = signIn)
}

/** Renders a loader's three states; [content] gets the loaded value. */
@Composable
fun <T : Any> PhaseContent(loader: Loader<T>, failureTitle: String, content: @Composable (T) -> Unit) {
    when (val phase = loader.phase) {
        Phase.Loading -> LoadingView()
        is Phase.Failed -> LoadFailureView(failureTitle, phase.failure, loader::retry)
        is Phase.Loaded -> content(phase.value)
    }
}

/** The end of a paged list whose next page failed: tap to try it again. */
@Composable
fun RetryRow(retry: () -> Unit) {
    AppRetryRow(stringResource(R.string.retry_more), retry)
}

