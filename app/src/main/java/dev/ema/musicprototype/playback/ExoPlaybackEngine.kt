package dev.ema.musicprototype.playback

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import dev.ema.musicprototype.ui.components.AmbientBeat
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.AudioStreams
import dev.ema.musicprototype.domain.VideoStreams
import okhttp3.OkHttpClient

/**
 * ExoPlayer with a two-entry playlist: the current track and the next one. ExoPlayer loads the
 * next audio entry when playback has spare bandwidth, so it starts on the same audio output with no gap
 * (and, with [GaplessMp4Extractor], no click). When it takes over, the finished entry is dropped
 * and [PlayerModel] supplies the following one.
 *
 * Audio streams in 1 MiB ranges ([StreamDataSource]) from URLs resolved as each entry first loads.
 * [PlaybackService] puts [sessionPlayer] in a media session: notification, lock screen, headset.
 * What happens is recorded in [events] (developer log and timeline).
 */
@OptIn(UnstableApi::class)
class ExoPlaybackEngine(
    private val context: Context,
    audio: AudioStreams,
    video: VideoStreams,
    http: OkHttpClient,
    private val events: PlaybackEvents,
) : PlaybackEngine {
    override var listener: PlaybackEngine.Listener? = null

    private val cache = StreamCache(audio, events)
    private val ambientBeatMonitor = AmbientBeatMonitor()
    private val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParams: Boolean): AudioSink? =
            super.buildAudioSink(context,enableFloatOutput,enableAudioOutputPlaybackParams)
                ?.let { BeatObservingAudioSink(it,ambientBeatMonitor) }
    }
    private val exo: ExoPlayer = ExoPlayer.Builder(context,renderers)
        .setMediaSourceFactory(
            TrackMediaSourceFactory(
                ProgressiveMediaSource.Factory(
                    StreamDataSource.Factory(OkHttpDataSource.Factory(http), cache, events),
                    ExtractorsFactory { arrayOf(GaplessMp4Extractor()) },
                ).setLoadErrorHandlingPolicy(StreamErrorPolicy()),
                DashMediaSource.Factory(
                    DefaultDashChunkSource.Factory(OkHttpDataSource.Factory(http)),
                    { ManifestDataSource(video, events) },
                ).setLoadErrorHandlingPolicy(StreamErrorPolicy()),
            ),
        )
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
    /** Five seconds of next-song audio; video isn't preloaded on a limited connection. */
    private val audioPreload = ExoPlayer.PreloadConfiguration(5_000_000L)

    private var sleepBoundaryReached = false
    private var sleepGain = 1f
    private var sleepBaseVolume: Float? = null
    private var unmuteVolume = exo.volume.takeIf { it>0f } ?: 1f

    /** What the media session controls: skips go to the queue, not to the two-entry playlist. */
    val sessionPlayer: Player = object : ForwardingPlayer(exo) {
        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS)
            .remove(Player.COMMAND_SET_REPEAT_MODE)
            .remove(Player.COMMAND_SET_SHUFFLE_MODE)
            .build()
        override fun isCommandAvailable(command: Int) = getAvailableCommands().contains(command)
        // The engine's window contains only two entries. Only PlayerModel can set queue modes.
        override fun setRepeatMode(repeatMode: Int) = Unit
        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) = Unit
        override fun play() {
            if(sleepBoundaryReached) this@ExoPlaybackEngine.setPlaying(true) else super.play()
        }
        override fun setPlayWhenReady(playWhenReady: Boolean) {
            if(playWhenReady && sleepBoundaryReached) this@ExoPlaybackEngine.setPlaying(true)
            else super.setPlayWhenReady(playWhenReady)
        }
        override fun setVolume(volume: Float) {
            if(!isCommandAvailable(Player.COMMAND_SET_VOLUME)) return
            val requested=volume.coerceIn(0f,1f)
            if(requested>0f) unmuteVolume=requested
            if(sleepBaseVolume != null) {
                sleepBaseVolume = requested
                exo.volume = requested * sleepGain
            } else super.setVolume(requested)
        }
        override fun getVolume(): Float = sleepBaseVolume ?: super.getVolume()
        override fun mute() {
            if(getVolume()>0f) setVolume(0f)
        }
        override fun unmute() {
            if(getVolume()==0f) setVolume(unmuteVolume)
        }
        override fun seekToNext() { listener?.onSkip(next = true) }
        override fun seekToNextMediaItem() { listener?.onSkip(next = true) }
        override fun seekToPrevious() { listener?.onSkip(next = false) }
        override fun seekToPreviousMediaItem() { listener?.onSkip(next = false) }
    }

    private val main = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            report()
            if (exo.playWhenReady) main.postDelayed(this, TICK_MILLIS)
        }
    }
    private var controller: ListenableFuture<MediaController>? = null

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                record(if (playWhenReady) "play" else "pause", PLAY_REASONS[reason])
                listener?.onPlayingChanged(playWhenReady)
                if(!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    sleepBoundaryReached = true
                    listener?.onSleepBoundary()
                }
                main.removeCallbacks(tick)
                if (playWhenReady) main.post(tick) else report()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                ambientBeatMonitor.invalidate()
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
                // The next entry is playing: the finished one goes, and the model moves on.
                if (exo.currentMediaItemIndex > 0) exo.removeMediaItems(0, exo.currentMediaItemIndex)
                Log.i(TAG, "advanced to the prepared next track")
                record("next track ${mediaItem?.mediaId} (gapless)")
                listener?.onAdvanced()
                report()
            }

            override fun onPlaybackStateChanged(state: Int) {
                record(STATES[state] ?: "state $state")
                // Ready: the length is known even while paused.
                if (state == Player.STATE_READY) report()
                if (state == Player.STATE_ENDED) listener?.onEnded()
            }

            override fun onPlayerError(error: PlaybackException) {
                val cause = generateSequence(error as Throwable) { it.cause }.filterIsInstance<StreamException>().firstOrNull()?.cause
                Log.w(TAG, "playback failed: ${error.errorCodeName} ${cause?.javaClass?.simpleName ?: ""}")
                events.record(PlaybackEvents.Kind.ERROR, "${exo.currentMediaItem?.mediaId} ${error.errorCodeName}: ${(cause ?: error.cause ?: error).message}")
                listener?.onFailed(cause ?: error)
            }

            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    // A controller can seek without calling PlaybackEngine.seek.
                    // Respect that position on resume, including after a timer stop.
                    sleepBoundaryReached = false
                    ambientBeatMonitor.invalidate()
                    record("seek ${old.positionMs / 1000} s → ${new.positionMs / 1000} s")
                }
            }

            override fun onTracksChanged(tracks: Tracks) = reportVideoQualities()

            override fun onVideoSizeChanged(videoSize: VideoSize) = reportVideoQualities()
        })
        exo.addAnalyticsListener(object : AnalyticsListener {
            // The sound card ran out of audio: an audible gap or crackle.
            override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
                events.record(PlaybackEvents.Kind.ERROR, "${exo.currentMediaItem?.mediaId} audio underrun, last fed $elapsedSinceLastFeedMs ms before")
            }

            // A video's segments (audio files log their own ranges in StreamDataSource).
            override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData) {
                val format = mediaLoadData.trackFormat ?: return
                if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA) return
                val what = if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO) "video ${format.height}p" else "video's audio"
                events.record(PlaybackEvents.Kind.CHUNK, "${mediaId(eventTime)} $what ${loadEventInfo.bytesLoaded / 1024} KiB", loadEventInfo.loadDurationMs)
            }

            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                events.record(PlaybackEvents.Kind.ERROR, "${mediaId(eventTime)} dropped $droppedFrames frames in $elapsedMs ms")
            }
        })
        // No picture until a surface shows it (see setVideoShown).
        setVideoShown(false)
    }

    /** The player a video surface draws from. */
    val videoPlayer: Player get() = exo

    /** Visual-only analysis. No change to volume, playback speed, gapless or output formats. */
    fun setAmbientBeatEnabled(enabled: Boolean,threshold: Float) =
        ambientBeatMonitor.setEnabled(enabled,threshold)
    fun ambientBeat(): AmbientBeat = if(exo.isPlaying) ambientBeatMonitor.current() else AmbientBeat()

    private fun mediaId(eventTime: AnalyticsListener.EventTime): String? =
        if (eventTime.timeline.isEmpty) null else eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem.mediaId

    /** Picture heights ExoPlayer can play for the current video, best first. */
    private fun reportVideoQualities() {
        val heights = exo.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group -> (0 until group.length).filter(group::isTrackSupported).map { group.getTrackFormat(it).height } }
            .filter { it > 0 }.distinct().sortedDescending()
        listener?.onVideoQualities(heights, exo.videoFormat?.height?.takeIf { heights.isNotEmpty() })
    }

    override fun setVideoShown(shown: Boolean) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !shown).build()
    }

    override fun setVideoQuality(height: Int?) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().apply {
            if (height == null) {
                // Follow the connection, up to what the screen can show.
                clearVideoSizeConstraints()
                setMinVideoSize(0, 0)
                setViewportSizeToPhysicalDisplaySize(true)
            } else {
                // Exactly this height, even above the screen's (the listener asked for it).
                clearViewportSizeConstraints()
                setMaxVideoSize(Int.MAX_VALUE, height)
                setMinVideoSize(0, height)
            }
        }.build()
        record(if (height == null) "video quality auto" else "video quality ${height}p")
    }

    /** What plays now, for the developer overlay (main thread). */
    class Stats(
        val trackId: String?,
        val state: String,
        val playing: Boolean,
        val positionMs: Long,
        /** Audio downloaded ahead of the position. */
        val bufferedAheadMs: Long,
        /** The entry prepared to follow, if any. */
        val nextId: String?,
        /** Which stream and how it was found (from the resolver). */
        val stream: String,
        val resolveTimings: Map<String, Long>,
        /** What the decoder gets: codec, sample rate, channels, gapless trim. */
        val audio: String,
        /** The picture being played: size, codec, bitrate (empty for audio). */
        val video: String,
    )

    fun stats(): Stats {
        val id = exo.currentMediaItem?.mediaId
        val stream = id?.let(cache::peek)
        val next = exo.currentMediaItemIndex + 1
        val audio = exo.audioFormat?.run {
            "$sampleMimeType ${sampleRate} Hz ${channelCount} ch, trim $encoderDelay/$encoderPadding"
        }
        return Stats(
            trackId = id, state = STATES[exo.playbackState] ?: "-", playing = exo.playWhenReady,
            positionMs = exo.currentPosition, bufferedAheadMs = exo.totalBufferedDuration,
            nextId = if (next < exo.mediaItemCount) exo.getMediaItemAt(next).mediaId else null,
            stream = stream?.format.orEmpty(), resolveTimings = stream?.timings.orEmpty(), audio = audio.orEmpty(),
            video = exo.videoFormat?.run { "${width}x$height $codecs ${bitrate / 1000} kbps" }.orEmpty(),
        )
    }

    private fun record(what: String, why: String? = null) =
        events.record(PlaybackEvents.Kind.PLAYER, listOfNotNull(exo.currentMediaItem?.mediaId, what, why?.let { "($it)" }).joinToString(" "))

    override fun load(media: PlaybackEngine.Media, next: PlaybackEngine.Media?, startAt: Double, play: Boolean) {
        sleepBoundaryReached = false
        connectSession()
        val startMs = (startAt * 1000).toLong()
        val following = exo.currentMediaItemIndex + 1
        if (following < exo.mediaItemCount && exo.getMediaItemAt(following).plays(media)) {
            // The prepared next entry: already loading or buffered, so it starts at once.
            exo.seekTo(following, startMs)
            exo.removeMediaItems(0, following)
            if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
        } else {
            exo.setMediaItems(listOf(mediaItem(media)), 0, startMs)
            exo.prepare()
        }
        setNext(next)
        exo.playWhenReady = play
        record("load at ${startMs / 1000} s", if (exo.playbackState == Player.STATE_READY) "already buffered" else null)
        report()
    }

    override fun setNext(next: PlaybackEngine.Media?) {
        exo.preloadConfiguration = if (next != null && !next.video) audioPreload else ExoPlayer.PreloadConfiguration.DEFAULT
        val following = exo.currentMediaItemIndex + 1
        if (next != null && exo.mediaItemCount == following + 1 && exo.getMediaItemAt(following).plays(next)) return
        if (following < exo.mediaItemCount) exo.removeMediaItems(following, exo.mediaItemCount)
        if (next != null && exo.mediaItemCount > 0) {
            exo.addMediaItem(mediaItem(next))
            record("prepares next ${next.track.id}${if (next.video) " (video)" else ""}")
        }
    }

    /** Whether this entry is [media]: the same track, as sound or as video. */
    private fun MediaItem.plays(media: PlaybackEngine.Media) = localConfiguration?.uri == uri(media)

    private fun uri(media: PlaybackEngine.Media) = if (media.video) TrackUris.video(media.track.id) else TrackUris.of(media.track.id)

    override fun setPlaying(playing: Boolean) {
        // After an error the player is idle; playing again retries the current entry.
        if (playing && exo.playbackState == Player.STATE_IDLE) exo.prepare()
        if (playing && (exo.playbackState == Player.STATE_ENDED || sleepBoundaryReached)) {
            sleepBoundaryReached = false
            exo.seekTo(0)
        }
        exo.playWhenReady = playing
    }

    override fun setPauseAtTrackEnd(enabled: Boolean) {
        exo.setPauseAtEndOfMediaItems(enabled)
    }

    override fun setSleepGain(gain: Float) {
        val next = gain.coerceIn(0f,1f)
        if(next == sleepGain) return
        if(next < 1f && sleepBaseVolume == null) sleepBaseVolume = exo.volume
        sleepGain = next
        val base = sleepBaseVolume ?: return
        exo.volume = base * next
        if(next == 1f) sleepBaseVolume = null
    }

    override fun seek(seconds: Double) {
        sleepBoundaryReached = false
        exo.seekTo((seconds * 1000).toLong())
        report()
    }

    override fun setRepeat(one: Boolean) {
        exo.repeatMode = if (one) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /** Resolved streams are forgotten, so the next songs are found again (e.g. at another audio quality). */
    fun forgetStreams() = cache.clear()

    override fun stop() {
        ambientBeatMonitor.invalidate()
        exo.stop()
        sleepBoundaryReached = false
        setPauseAtTrackEnd(false)
        // A time-based request can survive a temporary empty/loading queue.
        // The model owns the gain and restores it on cancel, expiry or reset.
        exo.clearMediaItems()
        cache.clear()
    }

    private fun report() {
        if (exo.mediaItemCount == 0) return
        val id = exo.currentMediaItem?.mediaId
        val positionMs = exo.currentPosition
        val durationMs = playbackDurationMs(exo.duration, positionMs, sleepBoundaryReached)
        if (id != null && durationMs != null) listener?.onDuration(id, durationMs / 1000.0)
        listener?.onPosition(positionMs / 1000.0)
    }

    /** Binds [PlaybackService] so the session (and, while playing, its foreground notification) exists. */
    private fun connectSession() {
        if (controller != null) return
        controller = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
    }

    /** The entries ExoPlayer holds now: the current track and the prepared next one. */
    fun playlist(): List<MediaItem> = (0 until exo.mediaItemCount).map(exo::getMediaItemAt)

    /** How [media] is described to ExoPlayer and the media session (title, artist, artwork for the notification). */
    fun mediaItem(media: PlaybackEngine.Media): MediaItem = MediaItem.Builder()
        .setMediaId(media.track.id)
        .setUri(uri(media))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(media.track.title)
                .setArtist(media.track.artist)
                .setAlbumTitle(media.track.album)
                .setArtworkUri((media.track.artwork as? Artwork.Remote)?.url?.toUri())
                .setDurationMs(media.track.duration?.let { (it * 1000).toLong() })
                .build(),
        )
        .build()

    companion object {
        private const val TAG = "Playback"
        private val STATES = mapOf(
            Player.STATE_IDLE to "idle", Player.STATE_BUFFERING to "buffering", Player.STATE_READY to "ready", Player.STATE_ENDED to "ended",
        )
        private val PLAY_REASONS = mapOf(
            Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST to "app or system controls",
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS to "another app took audio",
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY to "headphones unplugged",
            Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE to "remote",
            Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM to "end of track",
            Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG to "suppressed too long",
        )
        /** How often the position is reported while playing. */
        const val TICK_MILLIS = 250L
    }
}
