package dev.ema.musicprototype.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.VideoStreams
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Serves a video's DASH manifest at `ytm-video:<videoId>`: resolving the video (every quality, one
 * solver call) when ExoPlayer first asks for it, then handing over the [DashManifest] text. Picture
 * and sound segments then come straight from the resolved URLs. Not cached: a retry gets fresh URLs.
 */
@OptIn(UnstableApi::class)
class ManifestDataSource(private val streams: VideoStreams, private val events: PlaybackEvents) : DataSource {
    private var manifest: ByteArrayDataSource? = null
    private val listeners = mutableListOf<TransferListener>()

    override fun open(dataSpec: DataSpec): Long {
        val id = TrackUris.videoId(dataSpec.uri) ?: throw IOException("not a video uri")
        val started = events.clock()
        val stream = try {
            runBlocking { streams.video(id) }
        } catch (e: PlaybackException) {
            events.record(PlaybackEvents.Kind.ERROR, "$id video not resolved: ${e.message}", events.clock() - started)
            throw StreamException(e)
        }
        val heights = stream.video.mapNotNull { it.height }.distinct().sortedDescending().joinToString("/") { "${it}p" }
        val steps = stream.timings.entries.joinToString(" ") { (step, ms) -> "$step $ms" }
        events.record(PlaybackEvents.Kind.RESOLVE, "$id video ${stream.video.size} formats ($heights) [$steps]", events.clock() - started)
        val source = ByteArrayDataSource(DashManifest.write(stream).toByteArray()).also { manifest = it }
        listeners.forEach(source::addTransferListener)
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = manifest?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = manifest?.uri

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun close() {
        manifest?.close()
        manifest = null
    }
}

/**
 * Picks how a track is played from its address: audio as one progressive file in ranges
 * ([StreamDataSource], gapless), video as DASH from a manifest ([ManifestDataSource]).
 */
@OptIn(UnstableApi::class)
class TrackMediaSourceFactory(
    private val audio: ProgressiveMediaSource.Factory,
    private val video: DashMediaSource.Factory,
) : MediaSource.Factory {

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        return if (uri?.scheme == TrackUris.VIDEO_SCHEME) video.createMediaSource(mediaItem) else audio.createMediaSource(mediaItem)
    }

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        audio.setDrmSessionManagerProvider(drmSessionManagerProvider)
        video.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        audio.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        video.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER, C.CONTENT_TYPE_DASH)
}
