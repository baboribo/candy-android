package dev.ema.musicprototype.domain

/**
 * Where one track's audio can be streamed from, until [expiresAtMillis] (wall clock).
 * [format] and [timings] are for developer views (log, overlay): which stream it is, and how long
 * each step of finding it took, in milliseconds.
 */
class AudioStream(
    val url: String,
    val expiresAtMillis: Long?,
    val format: String = "",
    val timings: Map<String, Long> = emptyMap(),
) {
    fun isFresh(forMillis: Long, now: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis == null || expiresAtMillis - now > forMillis

    // Signed URLs stay out of logs.
    override fun toString() = "AudioStream(redacted)"
}

/** Finds a track's audio for the signed-in session. How (formats, signatures) stays behind it. */
fun interface AudioStreams {
    suspend fun stream(trackId: String): AudioStream
}

/**
 * One stream of a video at one quality (or its sound), as the service splits them: the URL, what
 * it is, and where in the file its header ([initRange]) and its table of segments ([indexRange]) are.
 */
class StreamFormat(
    val url: String,
    val itag: Int,
    /** With codecs, as the service writes it: `video/mp4; codecs="avc1.640028"`. */
    val mimeType: String,
    val bitrate: Int,
    val width: Int?,
    val height: Int?,
    val fps: Int?,
    val initRange: LongRange,
    val indexRange: LongRange,
) {
    override fun toString() = "StreamFormat($itag, ${height ?: "audio"})"
}

/** A video's streams: every picture quality on offer, and the sound that goes with them. */
class VideoStream(
    val video: List<StreamFormat>,
    val audio: StreamFormat,
    val durationSeconds: Double,
    /** How long each step of finding it took, in milliseconds (developer views). */
    val timings: Map<String, Long> = emptyMap(),
)

/** Finds a video's streams for the signed-in session. */
fun interface VideoStreams {
    suspend fun video(trackId: String): VideoStream
}

/** Why a track's audio could not be found. */
sealed class PlaybackException(message: String) : Exception(message) {
    class SignedOut : PlaybackException("not signed in, or the session expired")
    /** The service won't play it here (its own status, e.g. UNPLAYABLE, LOGIN_REQUIRED). */
    class Unplayable(val status: String) : PlaybackException("unplayable: $status")
    class NoAudioFormat : PlaybackException("no audio format")
    /** The video has no picture streams that can be played in segments. */
    class NoVideoFormat : PlaybackException("no video format")
    /** The signature solver couldn't be loaded or run. */
    class SolverFailed(reason: String) : PlaybackException("solver: $reason")
    /**
     * The solver ran but couldn't solve this player's challenges: YouTube changed its player beyond
     * what the pinned solver release understands. Every track fails until the release is updated.
     */
    class SolverOutdated(val playerId: String) : PlaybackException("solver can't solve player $playerId")
    class Http(val status: Int) : PlaybackException("HTTP $status")
    class Offline : PlaybackException("offline")
    class UnexpectedResponse(reason: String) : PlaybackException("unexpected: $reason")
}
