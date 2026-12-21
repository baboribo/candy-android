package dev.ema.musicprototype.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.ema.musicprototype.app.LoadFailure
import kotlinx.coroutines.CancellationException

sealed interface Phase<out T> {
    data object Loading : Phase<Nothing>
    data class Loaded<T>(val value: T) : Phase<T>
    data class Failed(val failure: LoadFailure) : Phase<Nothing>
}

/**
 * Loaded pages by key, so returning to a tab or popping back to a page shows what was loaded
 * instead of requesting it again. Holds the [capacity] most recently used pages; a new signed-in
 * session starts a new cache.
 */
class ScreenCache(private val capacity: Int = 32) {
    /** A loaded value and the catalog revision it was loaded at. */
    class Entry<T>(val value: T, val revision: Int, val partial: Boolean = false)

    private val entries = object : LinkedHashMap<String, Entry<Any>>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry<Any>>?) = size > capacity
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String): Entry<T>? = entries[key] as Entry<T>?

    fun put(key: String, value: Any, revision: Int, partial: Boolean = false) { entries[key] = Entry(value, revision, partial) }
}

/**
 * One page's data: shown from the cache when there, loaded when not, and loaded again in place
 * after a pull to refresh or a write that changed it ([revision]). Only the first load shows its
 * failure; later ones keep what's shown.
 */
@Stable
class Loader<T : Any>(
    private val key: String,
    private val cache: ScreenCache,
    private val progressiveLoad: (suspend ((T) -> Unit) -> T)? = null,
    private val load: suspend () -> T,
) {
    var phase: Phase<T> by mutableStateOf(cache.get<T>(key)?.let { Phase.Loaded(it.value) } ?: Phase.Loading)
        private set

    /** A pull to refresh in progress: what's shown stays until the new value arrives. */
    var isRefreshing by mutableStateOf(false)
        private set

    /** Last progressive load stopped with only some pages available. */
    var hasPartialFailure by mutableStateOf(cache.get<T>(key)?.partial == true)
        private set

    // Counters, not flags: every retry and refresh is a new request, even one asked for in the
    // same frame the previous one ended.
    private var attempt by mutableIntStateOf(0)
    private var refreshes by mutableIntStateOf(0)

    /** The loaded value, if any (for titles shown before the content). */
    val value: T? get() = (phase as? Phase.Loaded<T>)?.value

    fun retry() {
        phase = Phase.Loading
        attempt++
    }

    /** Loads again in place (pull to refresh); a failure keeps what's shown. */
    fun refresh() {
        if (phase !is Phase.Loaded || isRefreshing) return
        isRefreshing = true
        refreshes++
    }

    /**
     * Keeps the value current while the screen shows. Requests run one at a time; a retry,
     * refresh or new [revision] that comes in meanwhile is handled when the current one ends.
     */
    suspend fun keepCurrent(revision: () -> Int) {
        snapshotFlow { Trigger(attempt, refreshes, revision()) }.collect { sync(it.revision) }
    }

    private data class Trigger(val attempt: Int, val refreshes: Int, val revision: Int)

    private suspend fun sync(revision: Int) {
        val stale = cache.get<T>(key)?.let { it.revision != revision } == true
        when {
            phase is Phase.Loading -> fetch(revision) { phase = Phase.Failed(it) }
            isRefreshing -> try { fetch(revision) {} } finally { isRefreshing = false }
            phase is Phase.Loaded && stale -> fetch(revision) {}
        }
    }

    private suspend inline fun fetch(revision: Int, onFailure: (LoadFailure) -> Unit) {
        val hadValue = phase is Phase.Loaded
        val wasPartial = hasPartialFailure
        var partial: T? = null
        hasPartialFailure = false
        try {
            val value = progressiveLoad?.invoke { page ->
                partial = page
                // Refreshes keep the old complete feed visible until the replacement is ready.
                if (!hadValue) phase = Phase.Loaded(page)
            } ?: load()
            cache.put(key, value, revision)
            phase = Phase.Loaded(value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (hadValue) {
                // A failed refresh must not hide the retry action for an older incomplete feed.
                hasPartialFailure = wasPartial
            } else {
                // Later pages can fail on a slow connection; retain whatever was already shown.
                val preview = partial
                if (preview != null) {
                    cache.put(key, preview, revision, partial = true)
                    phase = Phase.Loaded(preview)
                    hasPartialFailure = true
                } else onFailure(LoadFailure.of(e))
            }
        }
    }
}

/**
 * A [Loader] for [key] while the caller is shown: leaving the screen cancels its request and
 * coming back loads again (or shows the cached value). [revision] is read as snapshot state.
 */
@Composable
fun <T : Any> rememberLoader(
    key: String, cache: ScreenCache, revision: () -> Int = { 0 },
    progressiveLoad: (suspend ((T) -> Unit) -> T)? = null,
    load: suspend () -> T,
): Loader<T> {
    val currentLoad by rememberUpdatedState(load)
    val currentProgressiveLoad by rememberUpdatedState(progressiveLoad)
    val currentRevision by rememberUpdatedState(revision)
    val loader = remember(key, cache) {
        Loader(key, cache, progressiveLoad = { onPage ->
            currentProgressiveLoad?.invoke(onPage) ?: currentLoad()
        }) { currentLoad() }
    }
    LaunchedEffect(loader) { loader.keepCurrent { currentRevision() } }
    return loader
}
