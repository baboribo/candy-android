package dev.ema.musicprototype.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.mp4.Track

/**
 * Plays YouTube's fragmented AAC (itag 141/140) without a click or gap between songs.
 *
 * These files mark the encoder's priming with a single edit (media_time 1600) and end with a last
 * frame shortened in `trun` (the iOS spike, HANDOFF B3.2–B3.3). ExoPlayer's fragmented extractor
 * only shifts timestamps by that edit, so whole AAC frames are dropped or kept around the start,
 * and the padded end plays too. Here the edit becomes the format's encoder delay and padding instead,
 * which ExoPlayer trims sample-exactly, and a playlist plays back to back like the album does.
 *
 * Android's counterpart of the iOS app's moov rewrite (`edts` → `iTunSMPB`), on the parsed track.
 * Anything not laid out as verified is left to ExoPlayer as it is.
 */
@OptIn(UnstableApi::class)
class GaplessMp4Extractor : FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED) {
    override fun modifyTrack(track: Track?): Track? {
        val modified = super.modifyTrack(track) ?: return null
        val trim = gaplessTrim(modified) ?: return modified
        return modified.buildUpon()
            .setEditListDurations(null)
            .setEditListMediaTimes(null)
            .setFormat(modified.format.buildUpon().setEncoderDelay(trim.delay).setEncoderPadding(trim.padding).build())
            .build()
    }

    /** Samples to drop before and after the presented audio. */
    data class Trim(val delay: Int, val padding: Int, val samples: Long)

    companion object {
        private const val AAC_FRAME = 1024

        /**
         * The trim for the verified layout: AAC, one edit starting inside the media, the edit's length
         * equal to the media's (`mdhd`) length, the media timescale equal to the sample rate. Null otherwise.
         */
        fun gaplessTrim(track: Track): Trim? {
            val durations = track.editListDurations ?: return null
            val mediaTimes = track.editListMediaTimes ?: return null
            if (track.type != C.TRACK_TYPE_AUDIO || track.format.sampleMimeType != MimeTypes.AUDIO_AAC) return null
            if (durations.length() != 1 || mediaTimes.length() != 1) return null
            if (track.timescale.toInt() != track.format.sampleRate || track.movieTimescale <= 0) return null
            val priming = mediaTimes[0]
            val samples = durations[0] * track.timescale / track.movieTimescale
            if (priming <= 0 || priming >= Int.MAX_VALUE || samples <= 0) return null
            // mdhd in microseconds; equal to the edit within one sample.
            val mediaSamples = track.mediaDurationUs * track.timescale / C.MICROS_PER_SECOND
            if (kotlin.math.abs(mediaSamples - samples) > 1) return null
            val padding = ((AAC_FRAME - (priming + samples) % AAC_FRAME) % AAC_FRAME).toInt()
            return Trim(priming.toInt(), padding, samples)
        }
    }
}
