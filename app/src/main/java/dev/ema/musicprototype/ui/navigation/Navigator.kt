package dev.ema.musicprototype.ui.navigation

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Route

/** The app's top-level destinations, in the order the bar and the rail show them. */
enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, AppIcons.Home),
    LIBRARY(R.string.tab_library, AppIcons.Library),
    SEARCH(R.string.tab_search, AppIcons.Search),
}

/**
 * One back stack entry: a tab's root (no route) or a page. The serial keeps two visits to the
 * same page apart, so each keeps its own saved state (scroll position).
 */
data class PageKey(val route: Route?, val serial: Int)

/**
 * Where the listener is: the selected tab, one back stack per tab (Navigation 3 shows them), and
 * whether the full player covers the pages. A plain state holder for UI logic; one instance per
 * signed-in session, shared by every window size so folding keeps the place.
 *
 * The instance never changes while the session lasts, so handing it down through a static
 * composition local costs nothing; only composables that read its state recompose when it changes.
 */
@Stable
class Navigator(tab: Tab = Tab.HOME, showingPlayer: Boolean = false) {
    var tab by mutableStateOf(tab)
        private set

    /** The full-screen player (on Expanded, the full frame player). */
    var showingPlayer by mutableStateOf(showingPlayer)
        private set

    private val stacks = Tab.entries.associateWith { mutableStateListOf(PageKey(null, 0)) }
    private var serial = 1

    fun stack(of: Tab): List<PageKey> = stacks.getValue(of)

    /** Opens [route] on the current tab; the full player gives way to it. */
    fun navigate(route: Route) {
        stacks.getValue(tab).add(PageKey(route, serial++))
        showingPlayer = false
    }

    /** Back on the current tab; a tab's root stays. */
    fun back() {
        val stack = stacks.getValue(tab)
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Switches tabs; choosing the tab already shown returns it to its root. */
    fun select(target: Tab) {
        if (target != tab) { tab = target; return }
        val stack = stacks.getValue(target)
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun openPlayer() { showingPlayer = true }

    fun closePlayer() { showingPlayer = false }

    companion object {
        /** Keeps the tab and the player's state across process death; the pages start over. */
        val Saver = listSaver<Navigator, Any>(
            save = { listOf(it.tab.name, it.showingPlayer) },
            restore = { Navigator(Tab.valueOf(it[0] as String), it[1] as Boolean) },
        )
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator() }

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Navigator not provided") }
