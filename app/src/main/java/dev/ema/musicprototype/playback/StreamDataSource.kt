package dev.ema.musicprototype.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import dev.ema.musicprototype.domain.AudioStream
import dev.ema.musicprototype.domain.AudioStreams
import dev.ema.musicprototype.domain.PlaybackException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * A track as ExoPlayer addresses it, resolved only when it loads: its audio (`ytm-audio:<videoId>`)
 * or its video's manifest (`ytm-video:<videoId>`).
 */
object TrackUris {
    const val SCHEME = "ytm-audio"
    const val VIDEO_SCHEME = "ytm-video"
    fun of(trackId: String): Uri = Uri.fromParts(SCHEME, trackId, null)
    fun video(trackId: String): Uri = Uri.fromParts(VIDEO_SCHEME, trackId, null)
    fun trackId(uri: Uri): String? = if (uri.scheme == SCHEME) uri.schemeSpecificPart else null
    fun videoId(uri: Uri): String? = if (uri.scheme == VIDEO_SCHEME) uri.schemeSpecificPart else null
}

/** Resolving failed for a reason a retry won't fix (or the network); [cause] says which. */
class StreamException(override val cause: PlaybackException) : IOException(cause.message, cause)

/**
 * Resolved streams by track id, shared by every load. A stream is reused while it stays fresh for
 * [MIN_FRESH_MILLIS] (the URLs last about six hours); concurrent loads of one track resolve once.
 * The current song and the prefetched next one each resolve when ExoPlayer first opens them.
 */
class StreamCache(private val streams: AudioStreams, private val events: PlaybackEvents) {
    private val known = HashMap<String, CompletableDeferred<AudioStream>>()

    fun get(trackId: String): AudioStream = runBlocking {
        val (pending, owner) = synchronized(known) {
            val existing = known[trackId]
            val usable = existing != null && (!existing.isCompleted || existing.usable())
            if (usable) existing to false else CompletableDeferred<AudioStream>().also { known[trackId] = it } to true
        }
        if (owner) {
            val started = events.clock()
            try {
                val stream = streams.stream(trackId)
                val steps = stream.timings.entries.joinToString(" ") { (step, ms) -> "$step $ms" }
                events.record(PlaybackEvents.Kind.RESOLVE, "$trackId ${stream.format} [$steps]", events.clock() - started)
                pending.complete(stream)
            } catch (e: Throwable) {
                events.record(PlaybackEvents.Kind.ERROR, "$trackId not resolved: ${e.message}", events.clock() - started)
                synchronized(known) { if (known[trackId] === pending) known.remove(trackId) }
                pending.completeExceptionally(e)
            }
        }
        pending.await()
    }

    /** [trackId]'s stream if it has been resolved, without resolving it (developer views). */
    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun peek(trackId: String): AudioStream? = synchronized(known) { known[trackId] }
        ?.takeIf { it.isCompleted && it.getCompletionExceptionOrNull() == null }?.getCompleted()

    /** The service refused [trackId]'s URL (expired early or revoked): resolve it again next time. */
    fun forget(trackId: String) = synchronized(known) { known.remove(trackId) }

    fun clear() = synchronized(known) { known.clear() }

    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun CompletableDeferred<AudioStream>.usable() =
        runCatching { getCompleted().isFresh(MIN_FRESH_MILLIS) }.getOrDefault(false)

    companion object {
        const val MIN_FRESH_MILLIS = 10 * 60 * 1000L
    }
}

/**
 * Streams a track's audio the way YouTube's own player fetches it: in byte ranges of [CHUNK_BYTES]
 * from the resolved URL, one after another, instead of one open-ended request. ExoPlayer sees a
 * single continuous file and asks for any position (seeks start a new range there).
 * A range the service refuses (403: the URL expired or was revoked, e.g. after a long pause)
 * is asked for again once with a newly resolved URL.
 */
@OptIn(UnstableApi::class)
class StreamDataSource(
    private val upstream: HttpDataSource,
    private val cache: StreamCache,
    private val events: PlaybackEvents,
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(private val upstream: HttpDataSource.Factory, private val cache: StreamCache, private val events: PlaybackEvents) : DataSource.Factory {
        override fun createDataSource() = StreamDataSource(upstream.createDataSource(), cache, events)
    }

    private var spec: DataSpec? = null
    private var trackId: String? = null
    private var url: String? = null
    /** Next byte to fetch, and where the request ends (exclusive; -1 = end of file). */
    private var position = 0L
    private var end = -1L
    /** The file's size, from the first range's Content-Range. */
    private var total = -1L
    private var chunkOpen = false
    /** Whether ExoPlayer was told the transfer started (and so must be told it ended). */
    private var transferring = false
    /** The open range: where it started and when (for the log). */
    private var chunkFrom = 0L
    private var chunkStartedAt = 0L

    override fun open(dataSpec: DataSpec): Long {
        val id = TrackUris.trackId(dataSpec.uri) ?: throw IOException("not a track uri")
        spec = dataSpec; trackId = id
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) -1 else dataSpec.position + dataSpec.length
        total = -1
        transferInitializing(dataSpec)
        url = resolve(id)
        openChunk()
        transferStarted(dataSpec)
        transferring = true
        return when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            total >= 0 -> total - dataSpec.position
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    private fun resolve(id: String): String = try {
        cache.get(id).url
    } catch (e: PlaybackException) {
        throw StreamException(e)
    }

    /** Opens the next range at [position]; a refused URL (403) is resolved again and tried once more. */
    private fun openChunk() {
        val limit = listOf(end, total).filter { it >= 0 }.minOrNull()
        val length = if (limit == null) CHUNK_BYTES else minOf(CHUNK_BYTES, limit - position)
        chunkStartedAt = events.clock()
        fun request() = upstream.open(DataSpec.Builder().setUri(url!!).setPosition(position).setLength(length).build())
        try {
            request()
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != 403) throw e
            val id = trackId!!
            events.record(PlaybackEvents.Kind.ERROR, "$id refused (403) at byte $position, resolving again")
            cache.forget(id)
            url = resolve(id)
            request()
        }
        chunkOpen = true
        chunkFrom = position
        if (total < 0) total = upstream.responseHeaders["Content-Range"]?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull() ?: -1
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            if (end in 0..position || (total in 0..position)) {
                // The file (or the requested part) is complete; the last range ended on its own.
                if (chunkOpen) closeChunk(finished = true)
                return C.RESULT_END_OF_INPUT
            }
            if (!chunkOpen) openChunk()
            val read = upstream.read(buffer, offset, length)
            if (read != C.RESULT_END_OF_INPUT) {
                position += read
                bytesTransferred(read)
                return read
            }
            // Continue short-but-progressing ranges, but never retry an empty one forever.
            val empty = position == chunkFrom
            closeChunk(finished = !empty)
            if (total < 0) return C.RESULT_END_OF_INPUT
            if (empty) throw IOException("empty audio range at byte $position")
        }
    }

    /** Closes the open range and logs it; [finished] false: stopped early (a seek, or the load ended). */
    private fun closeChunk(finished: Boolean) {
        chunkOpen = false
        upstream.close()
        val kib = (position - chunkFrom) / 1024
        val note = if (finished) "" else ", stopped early"
        events.record(PlaybackEvents.Kind.CHUNK, "$trackId bytes $chunkFrom+ $kib KiB$note", events.clock() - chunkStartedAt)
    }

    override fun getUri(): Uri? = spec?.uri

    override fun close() {
        if (spec == null) return
        try {
            if (chunkOpen) closeChunk(finished = false) else upstream.close()
        } finally {
            chunkOpen = false
            spec = null; url = null
            // Not when opening failed (e.g. the track couldn't be resolved): no transfer began.
            if (transferring) {
                transferring = false
                transferEnded()
            }
        }
    }

    companion object {
        /** Bytes per range request (about 30 s of 256 kbps AAC). */
        const val CHUNK_BYTES = 1L shl 20
    }
}

/** A track the service won't play (or a solver that can't) fails at once instead of being retried. */
@OptIn(UnstableApi::class)
class StreamErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val stream = generateSequence(info.exception as Throwable?) { it.cause }.filterIsInstance<StreamException>().firstOrNull()
        if (stream != null && stream.cause !is PlaybackException.Offline) return C.TIME_UNSET
        return super.getRetryDelayMsFor(info)
    }
}
