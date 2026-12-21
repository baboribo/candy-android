package dev.ema.musicprototype.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.ema.musicprototype.app.LoadFailure
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchResults
import dev.ema.musicprototype.domain.SearchScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * The Search tab: the query, where to search and for what, and what's shown for them. Kept
 * across tab switches, so returning to the tab shows the last results without searching again.
 */
@Stable
class SearchState(private val nowMillis: () -> Long = System::currentTimeMillis) {
    /** The search field's text (Compose's state-based text field). */
    val input = TextFieldState()
    val query: String get() = input.text.toString()
    var scope by mutableStateOf(SearchScope.CATALOG)
    var filter by mutableStateOf(SearchFilter.TOP)
    var shown by mutableStateOf<Shown>(Shown.Idle)
        private set

    /** What [shown] answers. */
    private var shownFor: Request? = null
    private var attempt by mutableIntStateOf(0)

    sealed interface Shown {
        data object Idle : Shown
        data object Loading : Shown
        data class Results(val results: SearchResults) : Shown
        data class Failed(val failure: LoadFailure) : Shown
    }

    private data class Request(val query: String, val scope: SearchScope, val filter: SearchFilter)
    private data class Cached(val results: SearchResults, val fetchedAt: Long)

    // Search result reuse is bounded and session-only. Library scope remains live after account edits.
    private val recentCatalog = object : LinkedHashMap<Request, Cached>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Request, Cached>?) = size > CACHE_SIZE
    }

    fun clear() {
        input.clearText()
        shown = Shown.Idle
        shownFor = null
    }

    fun retry() { attempt++ }

    /**
     * Searches while the screen shows: typing waits [DEBOUNCE_MS], and a new query, scope or
     * filter cancels the request in flight.
     */
    suspend fun searchAsTyped(catalog: MusicCatalog) {
        snapshotFlow { attempt to Request(query.trim(), scope, filter) }.collectLatest { (_, request) -> show(request, catalog) }
    }

    private suspend fun show(request: Request, catalog: MusicCatalog) {
        if (request.query.isEmpty()) { shown = Shown.Idle; shownFor = null; return }
        if (shownFor == request && shown is Shown.Results) return
        if (request.scope == SearchScope.CATALOG) {
            val cached = recentCatalog[request]
            if (cached != null && nowMillis() - cached.fetchedAt in 0 until CACHE_MILLIS) {
                shownFor = request
                shown = Shown.Results(cached.results)
                return
            }
        }
        delay(DEBOUNCE_MS)
        shown = Shown.Loading
        shown = try {
            val results = catalog.search(request.query, request.filter, request.scope)
            if (request.scope == SearchScope.CATALOG) recentCatalog[request] = Cached(results, nowMillis())
            Shown.Results(results).also { shownFor = request }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Shown.Failed(LoadFailure.of(e))
        }
    }

    companion object {
        const val DEBOUNCE_MS = 300L
        const val CACHE_MILLIS = 60_000L
        private const val CACHE_SIZE = 8
    }
}

/** Session-only recent searches (both reference apps show them on the empty Search page). */
class SearchHistory(private val capacity: Int = 10) {
    val recent = mutableStateListOf<BrowseItem>()

    fun record(item: BrowseItem) {
        recent.removeAll { it.id == item.id }
        recent.add(0, item)
        while (recent.size > capacity) recent.removeAt(recent.lastIndex)
    }

    fun clear() = recent.clear()
}
