package dev.ema.musicprototype.ui.state

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.ema.musicprototype.domain.CatalogContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull

/** One page of a list the service hands out in pages: its items and the token for the next. */
data class Page<T>(val items: List<T>, val next: CatalogContinuation?)

/**
 * A list the service pages (a playlist's songs, a library category): the pages loaded so far,
 * the next page's token, and whether the last attempt failed. Continuations repeat some of the
 * previous page's items, so items already shown (by [id]) are dropped.
 */
@Stable
class PagedList<T>(
    first: Page<T>,
    private val id: (T) -> String,
    private val fetch: suspend (CatalogContinuation) -> Page<T>,
) {
    var items by mutableStateOf(first.items)
        private set
    var failed by mutableStateOf(false)
        private set
    private var next by mutableStateOf(first.next)
    private var firstPageSize = first.items.size

    /** The next page's token while paging can go on (null at the end, or after a failure). */
    val pending: CatalogContinuation? get() = next.takeIf { !failed }

    /** Loads the next page, if there is one; a failure stops paging until [retry]. */
    suspend fun loadMore() {
        val token = pending ?: return
        try {
            val page = fetch(token)
            items = items + page.items.withoutIds(items)
            next = page.next
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    fun retry() { failed = false }

    /**
     * The first page loaded again (after an edit): it replaces the old first page, and the pages
     * loaded since stay instead of being dropped.
     */
    fun replaceFirstPage(page: Page<T>) {
        val later = items.drop(firstPageSize)
        items = page.items + later.withoutIds(page.items)
        firstPageSize = page.items.size
        if (later.isEmpty()) next = page.next
    }

    private fun List<T>.withoutIds(of: List<T>): List<T> {
        val known = of.mapTo(HashSet(), id)
        return filter { id(it) !in known }
    }
}

/** How close to the end of what's loaded the next page is requested, in items. */
const val LOAD_MORE_DISTANCE = 5

fun LazyListState.isNearEnd(): Boolean =
    (layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layoutInfo.totalItemsCount - LOAD_MORE_DISTANCE

fun LazyGridState.isNearEnd(): Boolean =
    (layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layoutInfo.totalItemsCount - LOAD_MORE_DISTANCE

/**
 * Loads [list]'s next page whenever the view nears its end ([nearEnd]); also when the loaded
 * items are too few to scroll. One page at a time; a failed page waits for [PagedList.retry].
 */
@Composable
fun LoadMoreEffect(list: PagedList<*>, nearEnd: () -> Boolean) {
    val currentNearEnd by rememberUpdatedState(nearEnd)
    LaunchedEffect(list) {
        // The token changes with every page, so a list that's still near its end asks again.
        snapshotFlow { list.pending.takeIf { currentNearEnd() } }.filterNotNull().collect { list.loadMore() }
    }
}
