package dev.ema.musicprototype.ui.state

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.testing.FakeCatalog
import dev.ema.musicprototype.testing.applySnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStateTest {
    private val catalog = FakeCatalog()
    private var timeMillis = 0L
    private val state = SearchState { timeMillis }

    private fun TestScope.type(text: String) {
        state.input.setTextAndPlaceCursorAtEnd(text)
        applySnapshot(); runCurrent()
    }

    private fun TestScope.start() {
        backgroundScope.launch { state.searchAsTyped(catalog) }
        runCurrent()
    }

    @Test fun searchesOnlyOnceTypingPauses() = runTest {
        start()
        type("B"); advanceTimeBy(100)
        type("Bl"); advanceTimeBy(100)
        type("Blue")
        advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        assertEquals(listOf("Blue"), catalog.searches)
        assertTrue(state.shown is SearchState.Shown.Results)
    }

    @Test fun anEmptyQueryShowsNothing() = runTest {
        start()
        type("Blue"); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        type("  ")
        assertEquals(SearchState.Shown.Idle, state.shown)
    }

    @Test fun librarySearchesAreNotReusedAfterSwitchingFilters() = runTest {
        start()
        state.scope = SearchScope.LIBRARY
        applySnapshot(); runCurrent()
        type("Blue"); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        state.filter = SearchFilter.SONGS; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        state.filter = SearchFilter.TOP; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        assertEquals(3, catalog.searches.size)
    }

    @Test fun expiredCatalogSearchIsFetchedAgain() = runTest {
        start()
        type("Blue"); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        state.filter = SearchFilter.SONGS; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        timeMillis = SearchState.CACHE_MILLIS
        state.filter = SearchFilter.TOP; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        assertEquals(3, catalog.searches.size)
    }

    @Test fun returningToTheSameRequestDoesntSearchAgain() = runTest {
        start()
        type("Blue"); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        state.filter = SearchFilter.SONGS; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        state.filter = SearchFilter.TOP; applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        // TOP is reused from the recent catalog results instead of another network request.
        assertEquals(2, catalog.searches.size)
        state.retry(); applySnapshot(); runCurrent(); advanceTimeBy(SearchState.DEBOUNCE_MS + 1)
        assertEquals(2, catalog.searches.size)
    }
}
