package dev.ema.musicprototype.ui.state

import dev.ema.musicprototype.domain.CatalogContinuation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PagedListTest {
    private val second = CatalogContinuation("2")
    private val third = CatalogContinuation("3")
    private var pages = mapOf(
        second to Page(listOf("c", "d", "e"), third),
        third to Page(listOf("f"), null),
    )
    private fun list() = PagedList(Page(listOf("a", "b", "c"), second), { it }) { pages.getValue(it) }

    @Test fun appendsPagesWithoutTheItemsAlreadyShown() = runTest {
        val list = list()
        list.loadMore()
        assertEquals(listOf("a", "b", "c", "d", "e"), list.items)
        list.loadMore()
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), list.items)
        assertNull(list.pending)
    }

    @Test fun aFailedPageStopsPagingUntilRetried() = runTest {
        val list = list()
        val good = pages
        pages = emptyMap()
        runCatching { list.loadMore() }
        // getValue on an empty map throws, as a failed request would.
        assertTrue(list.failed)
        assertNull(list.pending)
        pages = good
        list.retry()
        list.loadMore()
        assertEquals(5, list.items.size)
    }

    @Test fun aFailedEmptyPageKeepsItsContinuationRetryable() = runTest {
        val more = PagedList(Page(emptyList<String>(), second), { it }) { token ->
            if (pages.isEmpty()) error("offline")
            pages.getValue(token)
        }
        val saved = pages
        pages = emptyMap()
        more.loadMore()
        assertTrue(more.failed)
        assertTrue(more.items.isEmpty())
        assertNull(more.pending)
        pages = saved
        more.retry()
        assertEquals(second, more.pending)
        more.loadMore()
        assertEquals(listOf("c", "d", "e"), more.items)
    }

    @Test fun aReloadedFirstPageKeepsThePagesLoadedSince() = runTest {
        val list = list()
        list.loadMore()
        // An edit removed "b" from the first page.
        list.replaceFirstPage(Page(listOf("a", "c"), second))
        assertEquals(listOf("a", "c", "d", "e"), list.items)
        assertEquals(third, list.pending)
    }

}
