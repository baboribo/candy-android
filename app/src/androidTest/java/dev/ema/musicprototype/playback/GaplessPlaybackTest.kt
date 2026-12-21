package dev.ema.musicprototype.playback

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.AssetDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Two songs cut from one continuous 441 Hz sine (6.000 s at 44.1 kHz = 264,600 samples), each
 * encoded on its own as fragmented AAC laid out like YouTube's itag 141: priming as a single edit,
 * the edit's length equal to `mdhd`. Played back to back, the audio ExoPlayer writes out must be
 * the original samples exactly, with the cut between the songs as smooth as the sine around it.
 *
 * One thing is left at the very end: ExoPlayer can't tell the last item's end of stream from a drain
 * mid-stream, so it plays that item's padding (here 506 samples, 11 ms of decoder tail). Only the end
 * of the whole queue has it; padding between songs is trimmed (song A's 110 samples here).
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class GaplessPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** Song A's length as ExoPlayer reported it (ms), from the last [play]. */
    private var firstDurationMs = 0L

    /** First channel of everything the audio sink received, in playback order (the test files are mono). */
    private fun play(observeBeat: Boolean=false,extractor: () -> Extractor): ShortArray {
        val samples = ShortArrayBuilder()
        val tee = TeeAudioProcessor(object : TeeAudioProcessor.AudioBufferSink {
            @Volatile var channels = 1
            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) { channels = channelCount }
            override fun handleBuffer(buffer: ByteBuffer) {
                val shorts = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
                while (shorts.remaining() >= channels) { samples.add(shorts.get()); repeat(channels - 1) { shorts.get() } }
            }
        })
        val monitor=AmbientBeatMonitor().apply { setEnabled(observeBeat,.75f) }
        val renderers = object : DefaultRenderersFactory(instrumentation.targetContext) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink {
                val sink=DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(tee)).build()
                return if(observeBeat) BeatObservingAudioSink(sink,monitor) else sink
            }
        }
        val ended = CountDownLatch(1)
        var error: Throwable? = null
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(instrumentation.targetContext, renderers)
                .setMediaSourceFactory(
                    ProgressiveMediaSource.Factory({ AssetDataSource(instrumentation.context) }, ExtractorsFactory { arrayOf(extractor()) }),
                )
                .build()
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY && player.currentMediaItemIndex == 0) firstDurationMs = player.duration
                    if (state == Player.STATE_ENDED) ended.countDown()
                }
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error = e; ended.countDown() }
            })
            player.setMediaItems(listOf(MediaItem.fromUri("asset:///sine_a.mp4"), MediaItem.fromUri("asset:///sine_b.mp4")))
            player.prepare()
            player.play()
        }
        assertTrue("playback ended", ended.await(30, TimeUnit.SECONDS))
        error?.let { throw AssertionError("playback failed", it) }
        instrumentation.runOnMainSync { player.release() }
        return samples.toArray()
    }

    /** Largest change from one sine period (100 samples) earlier, around [at] and over the steady middle of the first song. */
    private fun discontinuity(x: ShortArray, at: Int): Pair<Int, Int> {
        fun jump(range: IntRange) = range.maxOf { abs(x[it] - x[it - PERIOD]) }
        return jump(at - 200..at + 200) to jump(30_000..90_000)
    }

    @Test fun backToBackSongsKeepTheOriginalLengthAndPhase() {
        val gapless = play { GaplessMp4Extractor() }
        save("gapless.pcm", gapless)
        val gaplessDurationMs = firstDurationMs
        val (boundary, steady) = discontinuity(gapless, CUT)
        Log.i(TAG, "gapless: ${gapless.size} samples (want $TOTAL), jump at cut $boundary vs steady $steady")

        // For comparison: ExoPlayer's own handling of the same files.
        val plain = play { FragmentedMp4Extractor(SubtitleParser.Factory.UNSUPPORTED) }
        save("plain.pcm", plain)
        val plainJump = (CUT - 3000..CUT + 3000).filter { it in PERIOD until plain.size }.maxOf { abs(plain[it] - plain[it - PERIOD]) }
        Log.i(TAG, "plain: ${plain.size} samples (want $TOTAL), largest jump near cut $plainJump")

        assertEquals(TOTAL + LAST_PADDING, gapless.size)
        // The app shows this length when a listing has none (an artist's top songs): 2.9 s, not doubled.
        Log.i(TAG, "song A length reported: $gaplessDurationMs ms")
        assertEquals(2900.0, gaplessDurationMs.toDouble(), 30.0)
        // Separate encodes leave a small codec edge at the cut; untrimmed, it is a waveform jump.
        assertTrue("jump at cut $boundary vs untrimmed $plainJump", boundary * 10 < plainJump)
        assertTrue("jump at cut $boundary vs amplitude", boundary < AMPLITUDE / 50)
    }

    @Test fun visualBeatObserverDoesNotChangeGaplessPcm() {
        val plain=play { GaplessMp4Extractor() }
        val observed=play(observeBeat=true) { GaplessMp4Extractor() }
        assertEquals(plain.size,observed.size)
        assertTrue("identical decoded samples with visual analysis enabled",plain.contentEquals(observed))
    }

    @Test fun nativeSleepBoundaryStopsBeforeNextAndBeforeRepeat() {
        for(repeat in listOf(Player.REPEAT_MODE_OFF,Player.REPEAT_MODE_ONE)) {
            val paused=CountDownLatch(1)
            var index=-1
            var position=-1L
            var duration=-1L
            lateinit var player: ExoPlayer
            instrumentation.runOnMainSync {
                player=ExoPlayer.Builder(instrumentation.targetContext)
                    .setMediaSourceFactory(ProgressiveMediaSource.Factory(
                        {AssetDataSource(instrumentation.context)},ExtractorsFactory{arrayOf(GaplessMp4Extractor())}))
                    .build()
                player.setMediaItems(listOf(MediaItem.fromUri("asset:///sine_a.mp4"),MediaItem.fromUri("asset:///sine_b.mp4")))
                player.repeatMode=repeat
                player.setPauseAtEndOfMediaItems(true)
                player.addListener(object:Player.Listener {
                    override fun onPlayWhenReadyChanged(playWhenReady:Boolean,reason:Int) {
                        if(!playWhenReady&&reason==Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                            index=player.currentMediaItemIndex
                            position=player.currentPosition
                            duration=player.duration
                            paused.countDown()
                        }
                    }
                })
                player.prepare()
                player.play()
            }
            try {
                assertTrue("native pause before next/repeat",paused.await(30,TimeUnit.SECONDS))
                assertEquals(0,index)
                // Compare against the fixture, independently of the timeline sampled
                // by the callback. A premature pause with an equally short duration fails.
                val expectedMs = CUT * 1000L / 44_100
                Log.i(TAG, "sleep repeat=$repeat position=$position duration=$duration fixture=$expectedMs")
                assertEquals("native end position (repeat=$repeat, reported=$duration)",
                    expectedMs.toDouble(), position.toDouble(), 100.0)
                val reported = requireNotNull(playbackDurationMs(duration, position, pausedAtEnd = true))
                assertEquals("duration reported to the player model", expectedMs.toDouble(), reported.toDouble(), 100.0)
                assertTrue("native end agrees with reported duration", abs(position - reported) <= 100)
                instrumentation.runOnMainSync {
                    assertTrue(!player.playWhenReady)
                    assertEquals(0,player.currentMediaItemIndex)
                }
            } finally { instrumentation.runOnMainSync { player.release() } }
        }
    }

    /** Raw 16-bit samples for inspection off the device (app external files). */
    private fun save(name: String, x: ShortArray) {
        val bytes = ByteBuffer.allocate(x.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        x.forEach { bytes.putShort(it) }
        java.io.File(instrumentation.targetContext.getExternalFilesDir(null), name).writeBytes(bytes.array())
    }

    private class ShortArrayBuilder {
        private var data = ShortArray(1 shl 18)
        private var size = 0
        @Synchronized fun add(v: Short) {
            if (size == data.size) data = data.copyOf(size * 2)
            data[size++] = v
        }
        @Synchronized fun toArray() = data.copyOf(size)
    }

    companion object {
        private const val TAG = "GaplessTest"
        private const val TOTAL = 264_600
        /** Where song A ends (2.9 s). */
        private const val CUT = 127_890
        private const val PERIOD = 100
        /** Song B's last-frame padding: (1024 - (1024 + 136,710) % 1024) % 1024. */
        private const val LAST_PADDING = 506
        /** The sine at volume 0.5. */
        private const val AMPLITUDE = 16_384
    }
}
