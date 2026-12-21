package dev.ema.musicprototype.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.ui.state.Loader
import dev.ema.musicprototype.ui.state.ScreenCache
import dev.ema.musicprototype.ui.state.SearchHistory
import dev.ema.musicprototype.ui.state.rememberLoader

// What the shell hands every screen. Each value is one instance per signed-in session, so the
// static locals never change while a screen shows.

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }
val LocalScreenCache = staticCompositionLocalOf { ScreenCache() }
val LocalSearchHistory = staticCompositionLocalOf { SearchHistory() }

/**
 * A screen's [Loader] for [key], cached for the session, loading again when a write bumps one
 * of [scopes].
 */
@Composable
fun <T : Any> rememberLoader(
    key: String,
    scopes: List<CatalogScope> = emptyList(),
    progressiveLoad: (suspend ((T) -> Unit) -> T)? = null,
    load: suspend () -> T,
): Loader<T> {
    val changes = LocalGraph.current.changes
    return rememberLoader(key, LocalScreenCache.current, { scopes.sumOf(changes::revision) }, progressiveLoad, load)
}
