package dev.ema.musicprototype.ui.player

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.data.lyrics.reconnects
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.lyricsQuery
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.LocalGraph
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.coroutines.cancellation.CancellationException

internal sealed interface Found {
    data class Looking(val step: LyricsFinder.Step? = null, val answers: List<LyricsFinder.Answer> = emptyList()) : Found
    data class Some(val lyrics: Lyrics) : Found
    data object None : Found
    data object Failed : Found
}

internal enum class Making { NO, YES, FAILED }

/**
 * One transient request owner for the full player, keyed by the actual song-side query.
 * No lyric body is saved in the UI state registry. The finder remains the authority for
 * caching and Candy revalidation. Consumers share one in-flight lookup; later entrances
 * revalidate rather than treating an old body as permanent permission to display it.
 */
internal class PlayerLyricsSession(
    val query: LyricsQuery?,
    val serviceName: String,
    available: Boolean,
    private val revalidatePrefetch: Boolean = false,
) {
    var found by mutableStateOf<Found>(if (available) Found.Looking() else Found.None)
        internal set
    var making by mutableStateOf(Making.NO)
        internal set
    var lookup by mutableStateOf<LyricsFinder.Lookup?>(null)
        internal set
    var request by mutableIntStateOf(0)
        private set
    var retryEmpty by mutableStateOf(false)
        private set
    private var used by mutableStateOf(false)
    private var active by mutableStateOf(false)

    // Candy permission is not a permanent property of a prefetched document. A
    // completed background lookup may be stale by the time the first consumer opens.
    // Share a still-running lookup, but revalidate completed Candy prefetches on entry.
    private fun refreshOnEntry() =
        !active && (used || revalidatePrefetch) && found !is Found.Looking && query != null

    // Hide the old document even before the post-composition effect runs.
    val visibleFound: Found
        get() = if (refreshOnEntry()) Found.Looking() else found

    fun access(now: Boolean) {
        if (now && refreshOnEntry()) reload(false)
        if (now) used = true
        active = now
    }

    fun retry() = reload(true)

    private fun reload(retryMiss: Boolean) {
        if (query == null) return
        retryEmpty = retryMiss
        found = Found.Looking()
        lookup = null
        making = Making.NO
        request++
    }
}

/** Original lyrics prefetch starts on player open. Only viewing lyrics/settings may generate AI extras. */
@Composable
internal fun rememberPlayerLyricsSession(player: PlayerModel, active: Boolean): PlayerLyricsSession {
    val graph = LocalGraph.current
    val finder = graph.lyrics
    val query = player.currentItem?.lyricsQuery()?.withPlayingLength(player).takeIf { finder != null }
    val server = graph.lyricsExtras.takeIf { graph.settings.lyricsExtras.value }
    val session = remember(finder, query, server) {
        PlayerLyricsSession(query, finder?.serviceName.orEmpty(), query != null, revalidatePrefetch = finder?.hasCandy == true)
    }
    val context = LocalContext.current
    SideEffect { session.access(active) }
    LaunchedEffect(context, finder, session) {
        if (finder?.hasCandy == true) {
            context.getSystemService(ConnectivityManager::class.java)?.validatedConnections()?.reconnects()?.collect { session.retry() }
        }
    }
    // A retry, reconnect, track/length or extras setting change invalidates the previous result.
    val generation = session.request
    LaunchedEffect(finder, query, session, generation, server) {
        if (finder == null || query == null) return@LaunchedEffect
        session.lookup = null
        session.making = Making.NO
        session.found = Found.Looking()
        var step: LyricsFinder.Step? = null
        var answers = emptyList<LyricsFinder.Answer>()
        try {
            val result = finder.lookup(
                query, retryEmpty = session.retryEmpty,
                onStep = { if (session.request == generation) { step = it; session.found = Found.Looking(step, answers) } },
                onAnswer = { if (session.request == generation) { answers = answers + it; session.found = Found.Looking(step, answers) } },
            )
            currentCoroutineContext().ensureActive()
            if (session.request != generation) return@LaunchedEffect
            session.found = result.lyrics?.let(Found::Some) ?: Found.None
            session.lookup = result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            if (session.request == generation) session.found = Found.Failed
        }
    }
    // Do not spend AI requests simply because the player is open. Preserve the old opt-in
    // generation trigger (a lyrics consumer) and the server's mayRequestExtras / block checks.
    val result = session.lookup
    LaunchedEffect(session, generation, result, server, active) {
        session.making = Making.NO
        val lookup = result ?: return@LaunchedEffect
        val original = lookup.lyrics ?: return@LaunchedEffect
        if (!active || query == null || original.extras != null ||
            !lookup.mayRequestExtras || server == null || session.request != generation) return@LaunchedEffect
        try {
            if (!server.wanted(original, recheckBlocked = true)) return@LaunchedEffect
            currentCoroutineContext().ensureActive()
            if (session.request != generation) return@LaunchedEffect
            session.making = Making.YES
            val made = server.make(original, query, recheckBlocked = true)
            currentCoroutineContext().ensureActive()
            if (session.request != generation) return@LaunchedEffect
            session.making = if (made == null) Making.FAILED else Making.NO
            made?.let { session.found = Found.Some(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            if (session.request == generation) session.making = Making.FAILED
        }
    }
    return session
}

internal fun Lyrics.canShowReadings(): Boolean = !aiBlocked ||
    extras?.lines.orEmpty().any { line -> line.pieces.any { it.reading.isNotEmpty() } } ||
    lines.any { it.background?.pieces?.any { p -> p.reading.isNotEmpty() } == true }

internal fun Lyrics.canShowTranslation(): Boolean = !aiBlocked ||
    extras?.lines.orEmpty().any { it.translation.isNotBlank() } ||
    lines.any { it.background?.translation?.isNotBlank() == true }

/** Handoff lyricsText: original main lines, plus displayed translation when enabled.
 * Block-filtered human translations remain valid. Readings/timings are not clipboard text.
 */
internal fun Lyrics.copyableText(showTranslation: Boolean): String =
    lines.mapIndexed { index, line ->
        val translation = extras?.lines?.getOrNull(index)?.translation?.takeIf { showTranslation && it.isNotBlank() }
        listOfNotNull(line.text, translation).joinToString("\n")
    }.joinToString("\n")

private fun ConnectivityManager.validatedConnections(): Flow<Boolean> = callbackFlow {
    fun NetworkCapabilities?.online() = this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    // Initial observation is not a reconnect: entering the view already checks Candy.
    trySend(activeNetwork?.let { getNetworkCapabilities(it) }.online())
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            trySend(networkCapabilities.online())
        }
        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    try {
        registerDefaultNetworkCallback(callback)
    } catch (_: RuntimeException) {
        close()
        return@callbackFlow
    }
    awaitClose { unregisterNetworkCallback(callback) }
}

/** Listings can lack a song's length; the audio knows it once it plays, if the song side is what plays. */
private fun LyricsQuery.withPlayingLength(player: PlayerModel): LyricsQuery =
    if (durationSeconds == null && player.currentTrack?.id == videoId && player.duration > 0) copy(durationSeconds = player.duration) else this

