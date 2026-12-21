@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.ema.musicprototype.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import dev.ema.musicprototype.ui.components.AppNavigationItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.navigation.Navigator
import dev.ema.musicprototype.ui.navigation.Tab
import dev.ema.musicprototype.ui.player.MiniPlayerRow
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.MusicTheme
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.WidthClass
import dev.ema.musicprototype.ui.theme.WindowLayout

// The frame around the pages: a floating mini card and bottom tabs when folded,
// a rail plus the same card at the bottom-right when wide.

private val TabRowHeight = Size.navBottom
private val FadeAboveCard = 80.dp
private val CardSideMargin = 8.dp
private val WideCardMax = 400.dp

@Composable
internal fun compactContentPadding(showCard: Boolean): PaddingValues {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val card = if (showCard) Size.miniCard + CardSideMargin else 0.dp
    return PaddingValues(bottom = nav + TabRowHeight + card)
}

@Composable
internal fun wideContentPadding(showCard: Boolean): PaddingValues {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val card = if (showCard) Size.miniPlayer + CardSideMargin else 0.dp
    return PaddingValues(bottom = nav + card + Space.l)
}

/**
 * Scrim, floating card and tabs. Drawn above the pages. The scrim is behind the card and tabs.
 */
@Composable
internal fun CompactChrome(navigator: Navigator, playing: Boolean) {
    val showCard = playing && !navigator.showingPlayer
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cardBlock = if (showCard) Size.miniCard + CardSideMargin else 0.dp
    Box(Modifier.fillMaxSize()) {
        // The fade is the band above this column, so its bottom is the card's top however tall the
        // nav inset is. A shader that starts at alpha 0 is dropped on device GPUs; stepped rects blend.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(FadeAboveCard).cardFade())
            Column(Modifier.fillMaxWidth().background(AppColors.bgBase)) {
                if (showCard) {
                    MiniPlayerRow(navigator::openPlayer, modifier = Modifier.padding(horizontal = CardSideMargin))
                    Spacer(Modifier.height(CardSideMargin))
                }
                TabRow(navigator)
                Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
        AppSnackbarHost(
            Modifier.align(Alignment.BottomCenter).padding(bottom = nav + TabRowHeight + cardBlock + Space.s),
        )
    }
}

/** The tabs as rail items. */
@Composable
internal fun RailItems(navigator: Navigator) {
    Tab.entries.forEach { t ->
        AppNavigationItem(stringResource(t.label), t.icon, navigator.tab == t, { navigator.select(t) },
            modifier = Modifier.testTag("nav-tab-${t.name}"), rail = true)
    }
}

@Composable
private fun TabRow(navigator: Navigator) {
    Row(Modifier.fillMaxWidth().height(TabRowHeight)) {
        Tab.entries.forEach { t ->
            AppNavigationItem(stringResource(t.label), t.icon, navigator.tab == t, { navigator.select(t) },
                modifier = Modifier.weight(1f).testTag("nav-tab-${t.name}"))
        }
    }
}

/** Transparent at the top, bg.base at the bottom. Stepped rects, because a shader that starts at alpha 0 does not blend on device. */
private fun Modifier.cardFade(): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawBehind {
    val steps = 32
    val band = size.height / steps
    for (i in 0 until steps) {
        drawRect(
            AppColors.bgBase.copy(alpha = i / (steps - 1f)),
            topLeft = Offset(0f, band * i),
            size = androidx.compose.ui.geometry.Size(size.width, band + 1f),
        )
    }
}

/** Card and its short fade, above the wide page and below nothing else on that page. */
@Composable
internal fun WideChrome(navigator: Navigator, playing: Boolean) {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showCard = playing && !navigator.showingPlayer
    Box(Modifier.fillMaxSize()) {
        if (showCard) {
            val card = Modifier.align(Alignment.BottomEnd)
                .padding(end = CardSideMargin, bottom = CardSideMargin + nav)
                .widthIn(max = WideCardMax)
                .fillMaxWidth()
            Box(card.height(Size.miniPlayer + 40.dp).background(Brush.verticalGradient(
                0f to AppColors.bgBase.copy(alpha = 0f),
                1f to AppColors.bgBase,
            )))
            MiniPlayerRow(navigator::openPlayer, wide = true, modifier = card)
        }
        AppSnackbarHost(
            Modifier.align(Alignment.BottomEnd).padding(
                end = CardSideMargin,
                bottom = nav + (if (showCard) Size.miniPlayer + CardSideMargin else 0.dp) + Space.s,
            ),
        )
    }
}

@Preview(name = "Fold8 cover", widthDp = 444, heightDp = 701)
@Composable
private fun FoldedShellPreview() {
    MusicTheme {
        CompositionLocalProvider(LocalWindowLayout provides WindowLayout(WidthClass.COMPACT)) {
            CompactChrome(Navigator(), playing = false)
        }
    }
}

@Preview(name = "Fold8 inner", widthDp = 870, heightDp = 657)
@Composable
private fun UnfoldedShellPreview() {
    MusicTheme {
        CompositionLocalProvider(LocalWindowLayout provides WindowLayout(WidthClass.EXPANDED)) {
            WideChrome(Navigator(), playing = false)
        }
    }
}
