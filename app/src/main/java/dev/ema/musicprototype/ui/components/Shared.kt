@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.ema.musicprototype.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** The shell's shared-transition scope, for artwork that travels between surfaces. */
val LocalSharedTransition = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The visibility scope of whichever player surface (mini row or full screen) contains the caller. */
val LocalPlayerVisibility = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** The page transition (Navigation 3) the caller is in; null outside pages (player, sidebar). */
val LocalPageTransition = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The now-playing artwork, shared between the mini player and the full player; a no-op elsewhere. */
@Composable
fun Modifier.sharedPlayerArt(): Modifier {
    val shared = LocalSharedTransition.current ?: return this
    val visibility = LocalPlayerVisibility.current ?: return this
    return with(shared) {
        this@sharedPlayerArt.sharedElement(rememberSharedContentState("nowPlayingArt"), visibility)
    }
}

/**
 * A page's artwork, shared between the tile that opens the page and the page's header (keyed by
 * the page's route), so the tile grows into the header and shrinks back on back.
 */
@Composable
fun Modifier.sharedPageArt(key: Any?): Modifier {
    if (key == null) return this
    val shared = LocalSharedTransition.current ?: return this
    val page = LocalPageTransition.current ?: return this
    return with(shared) {
        this@sharedPageArt.sharedElement(rememberSharedContentState("art.$key"), page)
    }
}
