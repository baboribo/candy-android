package dev.ema.musicprototype.ui.state

import androidx.compose.runtime.mutableIntStateOf
import dev.ema.musicprototype.testing.applySnapshot
import dev.ema.musicprototype.testing.failure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoaderTest {
    private val cache = ScreenCache()
    private val revision = mutableIntStateOf(0)
    private var answer: () -> String = { "v1" }
    private var loads = 0

    private fun TestScope.loader(key: String = "page"): Loader<String> {
        val loader = Loader(key, cache) { loads++; answer() }
        backgroundScope.launch { loader.keepCurrent { revision.intValue } }
        runCurrent()
        return loader
    }

    /** A state change, then what the frame after it would run. */
    private fun TestScope.frame() { applySnapshot(); runCurrent() }

    @Test fun loadsOnceAndShowsTheCachedValueOnReturn() = runTest {
        assertEquals("v1", loader().value)
        val again = loader()
        assertEquals(Phase.Loaded("v1"), again.phase)
        assertEquals(1, loads)
    }

    @Test fun aFailedFirstLoadShowsAndCanBeRetried() = runTest {
        answer = { throw failure }
        val loader = loader()
        assertTrue(loader.phase is Phase.Failed)
        answer = { "v1" }
        loader.retry(); frame()
        assertEquals("v1", loader.value)
    }

    @Test fun refreshKeepsWhatsShownWhenItFails() = runTest {
        val loader = loader()
        answer = { throw failure }
        loader.refresh(); frame()
        assertFalse(loader.isRefreshing)
        assertEquals("v1", loader.value)
        answer = { "v2" }
        loader.refresh(); frame()
        assertEquals("v2", loader.value)
    }

    @Test fun aWriteThatChangedThePageLoadsItAgainInPlace() = runTest {
        val loader = loader()
        answer = { "v2" }
        revision.intValue++; frame()
        assertEquals("v2", loader.value)
        assertEquals(2, loads)
        // A screen opened later at the same revision uses the cache.
        loader()
        assertEquals(2, loads)
    }

    @Test fun progressivePageShowsBeforeCompletionAndSurvivesLaterFailure() = runTest {
        val continuation = CompletableDeferred<Unit>()
        val page = Loader<String>("progressive", cache, progressiveLoad = { publish ->
            publish("first")
            continuation.await()
            throw failure
        }) { error("full load should not run") }
        backgroundScope.launch { page.keepCurrent { 0 } }
        runCurrent()
        assertEquals("first", page.value)
        continuation.complete(Unit)
        runCurrent()
        assertEquals(Phase.Loaded("first"), page.phase)
        assertEquals("first", cache.get<String>("progressive")?.value)
        assertTrue(page.hasPartialFailure)
        assertEquals(true, cache.get<String>("progressive")?.partial)
        assertTrue(Loader("progressive", cache) { "unused" }.hasPartialFailure)
    }

    @Test fun progressiveRefreshKeepsPreviousFeedVisibleUntilComplete() = runTest {
        val continuation = CompletableDeferred<Unit>()
        // An existing cached page stays visible throughout a refresh.
        cache.put("refreshing", "old", 0)
        val cached = Loader<String>("refreshing", cache, progressiveLoad = { publish ->
            publish("first")
            continuation.await()
            "completed"
        }) { error("full load should not run") }
        backgroundScope.launch { cached.keepCurrent { 0 } }
        runCurrent()
        cached.refresh(); frame()
        assertEquals("old", cached.value)
        continuation.complete(Unit)
        runCurrent()
        assertEquals("completed", cached.value)
    }

    @Test fun retryingPartialHomeClearsFailureAndCompletesTheCache() = runTest {
        var attempts = 0
        val loader = Loader<String>("partial-home", cache, progressiveLoad = { publish ->
            attempts++
            publish(if (attempts == 1) "partial" else "complete")
            if (attempts <= 2) throw failure
            "complete"
        }) { error("full load should not run") }
        backgroundScope.launch { loader.keepCurrent { 0 } }
        runCurrent()
        assertEquals("partial", loader.value)
        assertTrue(loader.hasPartialFailure)

        loader.refresh(); frame()
        assertEquals("partial", loader.value)
        assertTrue(loader.hasPartialFailure)
        loader.refresh(); frame()
        assertEquals("complete", loader.value)
        assertFalse(loader.hasPartialFailure)
        assertEquals(false, cache.get<String>("partial-home")?.partial)
    }

    @Test fun theCacheDropsTheLeastRecentlyUsedPage() {
        val small = ScreenCache(capacity = 2)
        small.put("a", "A", 0); small.put("b", "B", 0)
        small.get<String>("a")
        small.put("c", "C", 0)
        assertEquals(null, small.get<String>("b"))
        assertEquals("A", small.get<String>("a")?.value)
    }
}
