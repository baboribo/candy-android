package dev.ema.musicprototype.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.mp4.Track
import com.google.common.primitives.ImmutableLongArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The layout the iOS spike measured on YouTube's itag 141 (HANDOFF B3.2–B3.3). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GaplessTrimTest {
    private fun track(
        samples: Long = 2_880_366, priming: Long = 1600, mdhdSamples: Long = samples,
        mime: String = MimeTypes.AUDIO_AAC, edits: Int = 1,
    ) = Track.Builder()
        .setId(1).setType(C.TRACK_TYPE_AUDIO)
        .setTimescale(44_100).setMovieTimescale(1000 * 44_100L / 44_100)
        .setDurationUs(samples * 1_000_000 / 44_100)
        .setMediaDurationUs(mdhdSamples * 1_000_000 / 44_100)
        .setFormat(Format.Builder().setSampleMimeType(mime).setSampleRate(44_100).setChannelCount(2).build())
        // The movie timescale here is 44100 so the edit is exact, as the iOS check required.
        .setMovieTimescale(44_100)
        .setEditListDurations(ImmutableLongArray.copyOf(LongArray(edits) { samples }))
        .setEditListMediaTimes(ImmutableLongArray.copyOf(LongArray(edits) { priming }))
        .build()

    @Test fun primingAndTheShortenedLastFrameBecomeEncoderDelayAndPadding() {
        val trim = GaplessMp4Extractor.gaplessTrim(track())!!
        assertEquals(1600, trim.delay)
        // (1600 + 2,880,366) frames of 1024 → the last one is short by this much.
        assertEquals((1024 - (1600 + 2_880_366) % 1024) % 1024, trim.padding)
        assertEquals(2_880_366L, trim.samples)
    }

    @Test fun otherLayoutsAreLeftToExoPlayer() {
        assertNull(GaplessMp4Extractor.gaplessTrim(track(mdhdSamples = 2_880_366 + 4096)))
        assertNull(GaplessMp4Extractor.gaplessTrim(track(priming = 0)))
        assertNull(GaplessMp4Extractor.gaplessTrim(track(edits = 2)))
        assertNull(GaplessMp4Extractor.gaplessTrim(track(mime = MimeTypes.AUDIO_OPUS)))
    }
}
