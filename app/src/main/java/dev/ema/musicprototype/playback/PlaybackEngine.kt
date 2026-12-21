package dev.ema.musicprototype.playback

import dev.ema.musicprototype.domain.Track

/**
 * Plays audio for [PlayerModel], which keeps the queue. The engine only knows the current track
 * and the one after it, prepared ahead so it follows without a gap.
 */
interface PlaybackEngine {
    /** What to play for one queue entry: a track's sound only, or its video with picture. */
    data class Media(val track: Track, val video: Boolean = false)

    interface Listener {
        /** Whether playback is wanted, including changes from outside the app (headset, notification, focus). */
        fun onPlayingChanged(playing: Boolean)
        fun onPosition(seconds: Double)
        /** The length of [trackId]'s audio, once known (listings like an artist's top songs omit it). */
        fun onDuration(trackId: String, seconds: Double)
        /** The prepared next track took over on its own at the end of the current one. */
        fun onAdvanced()
        /** The current track ended with nothing after it. */
        fun onEnded()
        /** Native pause at an armed current-item boundary, before the next item starts. */
        fun onSleepBoundary() {}
        fun onFailed(error: Throwable)
        /** Next or previous from outside the app (notification, lock screen, headset, watch). */
        fun onSkip(next: Boolean)
        /** A video's picture heights on offer, best first, and the one playing (null when none). */
        fun onVideoQualities(heights: List<Int>, playing: Int?) {}
    }

    var listener: Listener?

    /** Plays [media] from [startAt] seconds (or holds it paused), with [next] prepared after it. */
    fun load(media: Media, next: Media?, startAt: Double, play: Boolean)

    /** What follows the current entry changed (shuffle, more queue, a skip over unplayable entries). */
    fun setNext(next: Media?)

    fun setPlaying(playing: Boolean)
    /** Optional visual-independent sleep timer controls; no change to device volume. */
    fun setSleepGain(gain: Float) {}
    fun setPauseAtTrackEnd(enabled: Boolean) {}
    fun seek(seconds: Double)
    /** Repeat the current track instead of moving on. */
    fun setRepeat(one: Boolean)
    /** Nothing to play (sign-out, empty queue). */
    fun stop()

    /** Whether a video's picture is on screen; while it isn't, only its sound is downloaded. */
    fun setVideoShown(shown: Boolean)

    /** Holds videos at this picture height (e.g. 1080), or null to follow the connection. */
    fun setVideoQuality(height: Int?)
}

/**
 * At the native sleep boundary the decoder has already played to positionMs.
 * A shorter timeline estimate must not clamp that position backwards. Ordinary
 * seeks can be optimistic, so only use this lower bound on the end callback.
 */
internal fun playbackDurationMs(durationMs: Long, positionMs: Long, pausedAtEnd: Boolean): Long? =
    if (pausedAtEnd && positionMs > 0) maxOf(positionMs, durationMs)
    else durationMs.takeIf { it > 0 }
