@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.ema.musicprototype.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import android.net.ConnectivityManager
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.AccountSession
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.data.network.defaultNetworkValidation
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.ui.components.AppMessageDialog
import dev.ema.musicprototype.ui.components.AppDialogKind
import dev.ema.musicprototype.ui.components.CatalogSongMenuHost
import dev.ema.musicprototype.ui.components.AppTextButton
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.LocalPageTransition
import dev.ema.musicprototype.ui.components.LocalPlayerVisibility
import dev.ema.musicprototype.ui.components.LocalScreenCache
import dev.ema.musicprototype.ui.components.LocalSearchHistory
import dev.ema.musicprototype.ui.components.LocalSharedTransition
import dev.ema.musicprototype.ui.components.failureTitle
import dev.ema.musicprototype.ui.components.message
import dev.ema.musicprototype.ui.components.playbackFailureMessage
import dev.ema.musicprototype.ui.dev.PlaybackOverlays
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.navigation.Navigator
import dev.ema.musicprototype.ui.navigation.Tab
import dev.ema.musicprototype.ui.navigation.rememberNavigator
import dev.ema.musicprototype.ui.player.NowPlayingScreen
import dev.ema.musicprototype.ui.player.ProvidePlayerColors
import dev.ema.musicprototype.ui.screens.AboutSettingsScreen
import dev.ema.musicprototype.ui.screens.ArtistScreen
import dev.ema.musicprototype.ui.screens.DeveloperFlagsScreen
import dev.ema.musicprototype.ui.screens.DisplaySettingsScreen
import dev.ema.musicprototype.ui.screens.AmbientSettingsScreen
import dev.ema.musicprototype.ui.screens.HomeScreen
import dev.ema.musicprototype.ui.screens.LyricsSettingsScreen
import dev.ema.musicprototype.ui.screens.LibraryCategoryScreen
import dev.ema.musicprototype.ui.screens.LibraryScreen
import dev.ema.musicprototype.ui.screens.PlaybackSettingsScreen
import dev.ema.musicprototype.ui.screens.PlaylistScreen
import dev.ema.musicprototype.ui.screens.ReleaseScreen
import dev.ema.musicprototype.ui.screens.SearchScreen
import dev.ema.musicprototype.ui.screens.SettingsScreen
import dev.ema.musicprototype.ui.screens.SettingsSearchScreen
import dev.ema.musicprototype.ui.screens.StorageSettingsScreen
import dev.ema.musicprototype.ui.state.ScreenCache
import dev.ema.musicprototype.ui.state.SearchHistory
import dev.ema.musicprototype.ui.state.SearchState
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.currentWindowLayout
import dev.ema.musicprototype.ui.theme.motionShort

/**
 * Tabs with one back stack each (Navigation 3). The window size class picks the frame:
 * Compact, pages under a gradient with a floating mini card and tabs; from 500dp, a rail,
 * the page, and the same card. The player side panel is remembered in settings.
 * The stacks are the same in every frame, so folding or unfolding keeps where you are.
 */
@Composable
fun AppShell(graph: AppGraph) {
    val account = graph.account

    // A new sign-in or a sign-out: account data on screen belongs to the previous session.
    key(account.generation) {
        val cache = remember { ScreenCache() }
        val history = remember { SearchHistory() }
        val search = remember { SearchState() }
        val navigator = rememberNavigator()
        // Do not start this generation's watcher before the previous player's account state is reset.
        var sessionReady by remember { mutableStateOf(account.generation == 0) }
        LaunchedEffect(Unit) {
            if (account.generation > 0) graph.player.reset()
            sessionReady = true
        }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val context = LocalContext.current.applicationContext
        LaunchedEffect(lifecycle, context) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snapshotFlow { if (sessionReady) account.state else AccountSession.State.CHECKING }.collectLatest { state ->
                    if (state == AccountSession.State.SIGNED_IN) {
                        val connectivity = context.getSystemService(ConnectivityManager::class.java)
                        graph.actions.watchLikedSongs(connectivity.defaultNetworkValidation())
                    } else if (state == AccountSession.State.SIGNED_OUT) graph.actions.resetLikes()
                }
            }
        }
        CompositionLocalProvider(
            LocalGraph provides graph, LocalScreenCache provides cache, LocalSearchHistory provides history,
            LocalNavigator provides navigator,
        ) {
            ProvidePlayerColors(graph.player.currentTrack?.artwork) {
                Shell(graph, navigator, search)
            }
        }
    }

    if (account.isPresentingSignIn) SignInScreen(done = account::signInClosed)

    // A write that failed has already been undone on screen; say so once.
    graph.actions.failure?.let { failure ->
        AppMessageDialog(
            title = stringResource(failure.edit.failureTitle), message = failure.cause.message(),
            confirmLabel = stringResource(R.string.ok), onConfirm = graph.actions::dismissFailure,
            onDismissRequest = graph.actions::dismissFailure, kind = AppDialogKind.ERROR,
        )
    }

    // The song stopped; playing again retries it.
    graph.player.failure?.let { error ->
        AppMessageDialog(
            title = stringResource(R.string.playback_failed), message = playbackFailureMessage(error),
            confirmLabel = stringResource(R.string.ok), onConfirm = graph.player::dismissFailure,
            onDismissRequest = graph.player::dismissFailure, kind = AppDialogKind.ERROR,
        )
    }
}


@Composable
private fun Shell(graph: AppGraph, navigator: Navigator, search: SearchState) {
    val player = graph.player
    val layout = currentWindowLayout()
    // Only whether something is loaded matters here, not which song: a song change doesn't recompose the frame.
    val playing by remember(player) { derivedStateOf { player.currentTrack != null } }
    LaunchedEffect(playing) { if (!playing) navigator.closePlayer() }
    val signedOut = graph.account.justSignedOut
    val signedOutText = stringResource(R.string.signed_out_done)

    CompositionLocalProvider(LocalWindowLayout provides layout, LocalSnackbarHost provides remember { SnackbarHostState() }) {
        val snacks = LocalSnackbarHost.current
        LaunchedEffect(signedOut) {
            if (!signedOut) return@LaunchedEffect
            graph.account.justSignedOut = false
            snacks.showAppSnackbar(signedOutText, AppSnackbarKind.SUCCESS)
        }
        val showCard = playing && !navigator.showingPlayer
        val density = LocalDensity.current
        var railPx by remember { mutableIntStateOf(0) }
        val railStart = with(density) { railPx.toDp() }
        Box(Modifier.fillMaxSize()) {
            // Pages and the player share one layout. Chrome is a later sibling, so the scrim
            // paints above the page and above shared-element overlays, and the card paints above the scrim.
            SharedTransitionLayout(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSharedTransition provides this) {
                    Row(Modifier.fillMaxSize()) {
                        if (layout.usesRail) {
                            Box(Modifier.onSizeChanged { railPx = it.width }) {
                                WideNavigationRail { RailItems(navigator) }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            val contentPadding = if (layout.usesRail) wideContentPadding(showCard) else compactContentPadding(showCard)
                            TabPages(navigator, search, contentPadding)
                        }
                    }
                    AnimatedVisibility(
                        navigator.showingPlayer && playing,
                        Modifier.fillMaxSize(),
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        CompositionLocalProvider(LocalPlayerVisibility provides this) {
                            NowPlayingScreen(close = navigator::closePlayer)
                        }
                    }
                }
            }
            if (!navigator.showingPlayer) {
                if (layout.usesRail) {
                    Box(Modifier.fillMaxSize().padding(start = railStart)) { WideChrome(navigator, playing) }
                } else {
                    CompactChrome(navigator, playing)
                }
            }
            graph.engine?.let { engine ->
                PlaybackOverlays(
                    engine, graph.events, graph.settings.playbackOverlay.value, graph.settings.playbackTimeline.value,
                    Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(Space.s),
                )
            }
        }
    }
}

/**
 * The selected tab's back stack. Pages slide and support predictive back (Navigation 3's
 * defaults); switching tabs fades through. Each tab keeps its pages' state while another shows.
 */
@Composable
private fun TabPages(navigator: Navigator, search: SearchState, contentPadding: PaddingValues) {
    val shared = LocalSharedTransition.current
    val tabStates = rememberSaveableStateHolder()
    val tabFade = motionShort<Float>()
    // Existing navigation entries stay composed when the window width or the mini player changes.
    val pagePadding by rememberUpdatedState(contentPadding)
    AnimatedContent(
        navigator.tab, Modifier.fillMaxSize(), label = "tab",
        transitionSpec = {
            ContentTransform(fadeIn(tabFade), fadeOut(tabFade), sizeTransform = SizeTransform(clip = false))
        },
    ) { shown ->
        tabStates.SaveableStateProvider(shown.name) {
            NavDisplay(
                backStack = navigator.stack(shown),
                modifier = Modifier.fillMaxSize(),
                onBack = { navigator.back() },
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                sharedTransitionScope = shared,
                entryProvider = { key ->
                    NavEntry(key) {
                        CompositionLocalProvider(LocalPageTransition provides LocalNavAnimatedContentScope.current) {
                            CatalogSongMenuHost {
                                val route = key.route
                                if (route == null) TabRoot(shown, search, pagePadding) else Page(route, pagePadding)
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun TabRoot(tab: Tab, search: SearchState, contentPadding: PaddingValues) {
    when (tab) {
        Tab.HOME -> HomeScreen(contentPadding)
        Tab.LIBRARY -> LibraryScreen(contentPadding)
        Tab.SEARCH -> SearchScreen(search, contentPadding)
    }
}

@Composable
private fun Page(route: Route, contentPadding: PaddingValues) {
    when (route) {
        is Route.ReleasePage -> ReleaseScreen(route.id, contentPadding)
        is Route.PlaylistPage -> PlaylistScreen(route.id, contentPadding)
        is Route.ArtistPage -> ArtistScreen(route.id, contentPadding)
        is Route.LibraryPage -> LibraryCategoryScreen(route.category, contentPadding)
        Route.Settings -> SettingsScreen(contentPadding)
        Route.PlaybackSettings -> PlaybackSettingsScreen(contentPadding)
        Route.LyricsSettings -> LyricsSettingsScreen(contentPadding)
        Route.DisplaySettings -> DisplaySettingsScreen(contentPadding)
        Route.AmbientSettings -> AmbientSettingsScreen(contentPadding)
        Route.StorageSettings -> StorageSettingsScreen(contentPadding)
        Route.AboutSettings -> AboutSettingsScreen(contentPadding)
        Route.DeveloperFlags -> DeveloperFlagsScreen(contentPadding)
        Route.SettingsSearch -> SettingsSearchScreen(contentPadding)
    }
}
