package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/** An initial observation is not a reconnect, and repeated online notifications are ignored. */
internal fun Flow<Boolean>.reconnects(): Flow<Unit> =
    distinctUntilChanged().drop(1).filter { it }.map { Unit }

/** Candy's last confirmed result, distinct from an unavailable server or an ordinary miss. */
data class CandyLookup(
    val lyrics: Lyrics? = null,
    val blocked: Boolean = false,
    val mayRequestExtras: Boolean = false,
    val failure: Exception? = null,
)

fun interface CandyLyricsSource {
    suspend fun lookup(query: LyricsQuery): CandyLookup
}

/**
 * A song's lyrics: those made in the web editor ([edited]) when the song has them, as a person
 * fixed them; else the first of [timed] (asked in order, each only if the ones before had no
 * times) whose lyrics have times, as they follow the song; else [service]'s plain text (always
 * the right song), asked alongside from the start; else the first plain text a timed source had.
 * Candy is revalidated on every lookup; only original external lyrics (or a confirmed miss) are
 * kept in memory. A length learned later is a new query. External failures are not cached.
 */
class LyricsFinder(private val timed: List<LyricsSource>, private val service: LyricsSource, private val edited: CandyLyricsSource? = null) {
    val hasCandy: Boolean get() = edited != null

    data class Lookup(val lyrics: Lyrics?, val mayRequestExtras: Boolean = false)
    /** Who gives the plain text, asked alongside the timed sources from the start. */
    val serviceName: String get() = service.name
    private val lock = Mutex()
    private val found = object : LinkedHashMap<LyricsQuery, Lyrics?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LyricsQuery, Lyrics?>?) = size > KEEP
    }

    /** Which source is being waited for: a timed one, or the service's plain text after them. */
    data class Step(val source: String, val timed: Boolean)

    /**
     * How a source answered: [failed] when it couldn't be reached; [missed] when it had nothing
     * this lookup can use (a timed source: no lyrics with times; the service: no lyrics).
     */
    data class Answer(val source: String, val timed: Boolean, val failed: Boolean, val missed: Boolean)

    /**
     * Throws when every source failed (rather than having nothing). [onStep] hears each source as
     * it is waited for, and [onAnswer] each answer as it comes (nothing when the lyrics were
     * already known), to show while loading.
     */
    suspend fun find(query: LyricsQuery, onStep: (Step) -> Unit = {}, onAnswer: (Answer) -> Unit = {}): Lyrics? =
        lookup(query, onStep = onStep, onAnswer = onAnswer).lyrics

    suspend fun lookup(
        query: LyricsQuery, retryEmpty: Boolean = false,
        onStep: (Step) -> Unit = {}, onAnswer: (Answer) -> Unit = {},
    ): Lookup {
        val candy = edited?.let { attempt { it.lookup(query) }.getOrElse { CandyLookup(failure = it as Exception) } }
        candy?.lyrics?.let { return Lookup(it) }
        fun external(lyrics: Lyrics?) = Lookup(
            if (candy?.blocked == true) lyrics?.copy(aiBlocked = true) else lyrics,
            mayRequestExtras = candy?.mayRequestExtras == true,
        )
        lock.withLock {
            if (query in found && (!retryEmpty || found[query] != null)) return external(found[query])
        }
        return coroutineScope {
            val fromService = async {
                attempt { service.find(query) }.also {
                    onAnswer(Answer(service.name, timed = false, failed = it.isFailure, missed = it.getOrNull() == null))
                }
            }
            var timedFailed = false
            var timedPlain: Lyrics? = null
            for (source in timed) {
                onStep(Step(source.name, timed = true))
                val answer = attempt { source.find(query) }
                onAnswer(Answer(source.name, timed = true, failed = answer.isFailure, missed = answer.getOrNull()?.synced != true))
                if (answer.isFailure) { timedFailed = true; continue }
                val lyrics = answer.getOrNull()
                if (lyrics?.synced == true) {
                    fromService.cancel()
                    if (!timedFailed) lock.withLock { found[query] = lyrics }
                    return@coroutineScope external(lyrics)
                }
                timedPlain = timedPlain ?: lyrics
            }
            onStep(Step(service.name, timed = false))
            val plain = fromService.await()
            val result = plain.getOrNull() ?: timedPlain ?: plain.exceptionOrNull()?.takeIf { timedFailed }?.let { throw it }
            if (!timedFailed && !plain.isFailure) lock.withLock { found[query] = result }
            external(result)
        }
    }

    /** Forgets what was found, for a change of sources (a 실험실 switch). */
    suspend fun forget() {
        lock.withLock { found.clear() }
    }

    /** Like runCatching, but a cancelled lookup stays cancelled. */
    private inline fun <T> attempt(block: () -> T): Result<T> =
        try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    private companion object {
        const val KEEP = 100
    }
}
