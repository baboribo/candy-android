package dev.ema.musicprototype.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import dev.ema.musicprototype.domain.StreamFormat
import dev.ema.musicprototype.domain.VideoStream
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The manifest the app writes must read back, through ExoPlayer's own DASH parser, as the streams it came from. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DashManifestTest {
    private fun format(itag: Int, mime: String, height: Int?, bitrate: Int) = StreamFormat(
        url = "https://rr1.googlevideo.test/videoplayback?itag=$itag&n=x&sig=a%3Db", itag = itag, mimeType = mime, bitrate = bitrate,
        width = height?.let { it * 16 / 9 }, height = height, fps = height?.let { 30 },
        initRange = 0L..740L, indexRange = 741L..1500L,
    )

    private val stream = VideoStream(
        video = listOf(
            format(137, "video/mp4; codecs=\"avc1.640028\"", 1080, 4_000_000),
            format(136, "video/mp4; codecs=\"avc1.4d401f\"", 720, 2_000_000),
            format(248, "video/webm; codecs=\"vp9\"", 1080, 3_000_000),
        ),
        audio = format(141, "audio/mp4; codecs=\"mp4a.40.2\"", null, 256_000),
        durationSeconds = 283.12,
    )

    @Test fun exoPlayerReadsBackEveryStream() {
        val manifest = DashManifestParser().parse(Uri.parse("ytm-video:BzYnNdJhZQw"), DashManifest.write(stream).byteInputStream())
        assertEquals(283_120L, manifest.durationMs)
        val sets = manifest.getPeriod(0).adaptationSets
        // mp4 pictures, webm pictures, sound.
        assertEquals(listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO), sets.map { it.type })
        val mp4 = sets[0].representations
        assertEquals(listOf(1080, 720), mp4.map { it.format.height })
        assertEquals("avc1.640028", mp4[0].format.codecs)
        assertEquals(4_000_000, mp4[0].format.bitrate)
        // URLs come back exactly, query and all.
        assertEquals(stream.video[0].url, mp4[0].baseUrls[0].url)
        // Header and segment table where /player said.
        val index = mp4[0].indexUri!!
        assertEquals(741L, index.start)
        assertEquals(760L, index.length)
        assertEquals(741L, (mp4[0].initializationUri!!.length))
        assertEquals("mp4a.40.2", sets[2].representations[0].format.codecs)
    }
}
