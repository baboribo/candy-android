package dev.ema.musicprototype.ui.player

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.lyricsQuery
import dev.ema.musicprototype.playback.PlayerModel
import java.security.MessageDigest

/**
 * Only reading position and auto-follow state, not a lyric cache. The same instance lives above
 * the compact/wide branches, so even an immediate layout change uses the same LazyListState.
 * A new entry/document starts fresh. Save only a fingerprint and UI values across recreation.
 */
internal class LyricsViewportState(private var current: Document? = null) {
    internal class Document(
        val identity: String,
        val list: LazyListState = LazyListState(),
        following: Boolean = true,
        private var resumeAtMs: Long = 0L,
    ) {
        var following by mutableStateOf(following)
            private set

        fun pauseFollowing() {
            following = false
            // A drag is still in progress. Start the timeout when it finishes.
            resumeAtMs = 0L
        }

        fun remainingPause(durationMs: Long, nowMs: Long = SystemClock.elapsedRealtime()): Long {
            val remaining = if (resumeAtMs == 0L) durationMs else (resumeAtMs - nowMs).coerceIn(0L, durationMs)
            resumeAtMs = nowMs + remaining
            return remaining
        }

        fun resumeFollowing() {
            following = true
            resumeAtMs = 0L
        }

        fun savedValues(): List<Any> = listOf(
            identity, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, following, resumeAtMs,
        )
    }

    // Prepare during composition, then commit only after the new document is actually displayed.
    fun prepare(identity: String): Document = current?.takeIf { it.identity == identity } ?: Document(identity)
    fun commit(document: Document) { current = document }
    fun clear() { current = null }

    companion object {
        val Saver = listSaver<LyricsViewportState, Any>(
            save = { it.current?.savedValues().orEmpty() },
            restore = { saved ->
                LyricsViewportState(Document(
                    saved[0] as String,
                    LazyListState(saved[1] as Int, saved[2] as Int),
                    saved[3] as Boolean,
                    saved[4] as Long,
                ))
            },
        )
    }
}

/** Scope the viewport to the entry and its song-side lookup, not the displayed video variant. */
@Composable
internal fun rememberLyricsViewportState(player: PlayerModel): LyricsViewportState {
    val entry = player.currentItem
    return key(entry?.id, entry?.lyricsQuery()?.videoId) {
        rememberSaveable(saver = LyricsViewportState.Saver) { LyricsViewportState() }
    }
}

/**
 * Readings/translation enrichment alone keeps the same line correspondence. A different source,
 * original line text, background text or line timing gets a fresh viewport. No lyric text is saved.
 */
internal fun lyricsViewportKey(sourceVideoId: String, lyrics: Lyrics): String {
    val fields = buildString {
        fun field(value: String?) {
            append(value?.length ?: -1).append(':')
            if (value != null) append(value)
        }
        field(sourceVideoId)
        field(lyrics.source)
        field(lyrics.meta.source)
        field(lyrics.meta.sourceUrl)
        field(lyrics.synced.toString())
        for (line in lyrics.lines) {
            field(line.text)
            field(line.background?.text)
            field(line.startMs?.toString())
            field(line.endMs?.toString())
        }
    }
    return MessageDigest.getInstance("SHA-256").digest(fields.toByteArray(Charsets.UTF_8))
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
