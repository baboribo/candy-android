package dev.ema.musicprototype.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import dev.ema.musicprototype.ui.components.AmbientBeat
import java.nio.ByteOrder
import java.util.concurrent.Executor
import androidx.media3.exoplayer.audio.AudioSink
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

@OptIn(UnstableApi::class)
class BeatObservingAudioSinkTest {
    @Test fun configuredObserverAnalyzesOnlyOnceAndOnlyAtAudibleTime() {
        var jobs=0
        val monitor=AmbientBeatMonitor(Executor { task -> jobs++;task.run() })
        monitor.setEnabled(true,.3f)
        val data=ByteBuffer.allocateDirect(8192).order(ByteOrder.LITTLE_ENDIAN)
        repeat(4096) { data.putShort(20000.toShort()) }
        data.flip()
        var calls=0
        var position=999_999L
        val pts=1_000_000L
        val delegate=Proxy.newProxyInstance(AudioSink::class.java.classLoader,arrayOf(AudioSink::class.java)) { _,method,args ->
            when(method.name) {
                "handleBuffer" -> {
                    val actual=args!![0] as ByteBuffer
                    assertSame(data,actual)
                    assertEquals(pts,args[1])
                    assertEquals(1,args[2])
                    assertEquals(calls*4096,actual.position())
                    assertEquals(ByteOrder.LITTLE_ENDIAN,actual.order())
                    for(i in actual.position() until actual.limit() step 2) assertEquals(20000.toShort(),actual.getShort(i))
                    actual.position(actual.position()+4096)
                    ++calls==2
                }
                "getCurrentPositionUs" -> position
                else -> null
            }
        } as AudioSink
        val sink=BeatObservingAudioSink(delegate,monitor)
        val format=Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(1).setSampleRate(48000).setPcmEncoding(C.ENCODING_PCM_16BIT).build()
        sink.configure(AudioSink.AudioSinkConfig.Builder(format).build())
        assertFalse(sink.handleBuffer(data,pts,1))
        assertTrue(sink.handleBuffer(data,pts,1))
        assertEquals(1,jobs)
        assertEquals(8192,data.position())
        sink.getCurrentPositionUs(false)
        assertEquals(AmbientBeat(),monitor.current())
        position=1_070_000L
        sink.getCurrentPositionUs(false)
        assertTrue("enabled PCM analysis reaches the output clock",monitor.current().loud)
        sink.flush()
        sink.getCurrentPositionUs(false)
        assertEquals(AmbientBeat(),monitor.current())
    }

    @Test fun forwardingRetainsExactBufferTimestampAndPartialConsumption() {
        val buffer=ByteBuffer.allocateDirect(8).apply{putLong(1234L);flip()}
        var calls=0
        val delegate=Proxy.newProxyInstance(AudioSink::class.java.classLoader,arrayOf(AudioSink::class.java)) { _,method,args ->
            when(method.name) {
                "handleBuffer" -> {
                    val actual=args!![0] as ByteBuffer
                    assertSame(buffer,actual)
                    assertEquals(1234L,actual.getLong(0))
                    assertEquals(7000L,args[1])
                    assertEquals(1,args[2])
                    assertEquals(calls*4,actual.position())
                    actual.position(actual.position()+4)
                    ++calls==2
                }
                "getCurrentPositionUs" -> 8000L
                else -> null
            }
        } as AudioSink
        val sink=BeatObservingAudioSink(delegate,AmbientBeatMonitor())
        assertFalse(sink.handleBuffer(buffer,7000L,1))
        assertTrue(sink.handleBuffer(buffer,7000L,1))
        assertEquals(8,buffer.position())
        assertEquals(8000L,sink.getCurrentPositionUs(false))
        assertEquals(2,calls)
    }
}
