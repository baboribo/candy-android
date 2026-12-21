package dev.ema.musicprototype.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import dev.ema.musicprototype.ui.components.AmbientBeat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.*

/**
 * Read-only observer of the existing Media3 PCM sink. No processor, altered sample,
 * extra decoder, microphone permission, playback mode change or audio file.
 * A buffer is observed once even if the sink consumes it in several calls.
 */
@OptIn(UnstableApi::class)
internal class BeatObservingAudioSink(delegate: AudioSink,private val monitor: AmbientBeatMonitor):
    ForwardingAudioSink(delegate) {
    private var format: Format?=null
    private var pending: ByteBuffer?=null

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        super.configure(audioSinkConfig)
        format=audioSinkConfig.format
        pending=null
        monitor.invalidate()
    }
    override fun handleBuffer(buffer: ByteBuffer,presentationTimeUs: Long,encodedAccessUnitCount: Int): Boolean {
        if(pending!==buffer) {
            pending=buffer
            val f=format
            if(f!=null) try { monitor.observe(buffer,f,presentationTimeUs) } catch (_: RuntimeException) {
                // An optional visual effect may never prevent the original sink from receiving audio.
                monitor.invalidate()
            }
        }
        // Identical object, timestamp and access unit count, unchanged position.
        val consumed=super.handleBuffer(buffer,presentationTimeUs,encodedAccessUnitCount)
        if(consumed) pending=null
        return consumed
    }
    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also(monitor::outputPosition)
    override fun handleDiscontinuity() {
        pending=null
        monitor.invalidate()
        super.handleDiscontinuity()
    }
    override fun flush() { pending=null;monitor.invalidate();super.flush() }
    override fun reset() { pending=null;monitor.invalidate();super.reset() }
    override fun release() { pending=null;monitor.invalidate();super.release() }
}

private fun newAmbientBeatExecutor(): Executor = ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,
    ArrayBlockingQueue<Runnable>(4),
    { job -> Thread(job,"Candy ambient audio").apply { isDaemon=true;priority=Thread.NORM_PRIORITY-1 } },
    ThreadPoolExecutor.DiscardOldestPolicy()).apply { allowCoreThreadTimeOut(true) }

/** Timestamped, bounded analysis jobs. The playback thread copies a small sample at most;
 * the worker does all spectral analysis. Dropped work is preferable to delaying audio.
 */
@OptIn(UnstableApi::class)
internal class AmbientBeatMonitor(private val executor: Executor=newAmbientBeatExecutor()) {
    private val generation=AtomicInteger()
    private val playedUs=AtomicLong(Long.MIN_VALUE)
    @Volatile private var enabled=false
    @Volatile private var threshold=.75f
    private data class Point(val generation: Int,val us: Long,val beat: AmbientBeat)
    @Volatile private var points: List<Point> = emptyList()
    private var workerGeneration=-1
    private var spectrum: BassBandAnalyzer?=null
    private var lastEndUs=Long.MIN_VALUE
    fun setEnabled(on: Boolean,sensitivity: Float) {
        val next=sensitivity.coerceIn(.1f,1f)
        if(enabled!=on||threshold!=next) {
            enabled=false
            invalidate()
            threshold=next
            enabled=on
        }
    }
    fun invalidate() {
        generation.incrementAndGet()
        playedUs.set(Long.MIN_VALUE)
        points=emptyList()
    }
    fun outputPosition(us: Long) { if(enabled) playedUs.set(us) }

    fun observe(buffer: ByteBuffer,format: Format,pts: Long) {
        if(!enabled||format.sampleMimeType!=MimeTypes.AUDIO_RAW||pts==C.TIME_UNSET) return
        val channels=format.channelCount
        val rate=format.sampleRate
        val bytesPerSample=when(format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> return // Encoded passthrough/offload is deliberately not changed.
        }
        if(channels !in 1..8||rate !in 8000..192000) return
        val frameBytes=channels*bytesPerSample
        val frames=minOf(buffer.remaining()/frameBytes,8192)
        if(frames<=0) return
        val epoch=generation.get()
        val copy=ByteArray(frames*frameBytes)
        buffer.duplicate().get(copy)
        executor.execute {
            if(!enabled||generation.get()!=epoch) return@execute
            val expected=lastEndUs
            if(workerGeneration!=epoch||spectrum?.sampleRate!=rate||
                (expected!=Long.MIN_VALUE&&abs(pts-expected)>100_000L)) {
                workerGeneration=epoch
                spectrum=BassBandAnalyzer(rate)
                points=emptyList()
            }
            val analyser=requireNotNull(spectrum)
            val input=ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
            val measured=ArrayList<Point>(8)
            for(i in 0 until frames) {
                var mono=0f
                var peak=0f
                repeat(channels) {
                    val raw=if(bytesPerSample==2) input.short/32768f else input.float
                    val sample=if(raw.isFinite()) raw.coerceIn(-1f,1f) else 0f
                    mono+=sample/channels
                    peak=maxOf(peak,abs(sample))
                }
                val time=pts+i*1_000_000L/rate
                analyser.push(mono,peak,time,threshold)?.let { measured.add(Point(epoch,time,it)) }
            }
            lastEndUs=pts+frames*1_000_000L/rate
            if(enabled&&generation.get()==epoch&&measured.isNotEmpty()) {
                // A bounded window of measured PTS values. Never display a decoded-ahead beat
                // until that timestamp reaches the sink's actual playback clock.
                points=(points.filter { it.generation==epoch }+measured).takeLast(240)
            }
        }
    }

    fun current(): AmbientBeat {
        if(!enabled) return AmbientBeat()
        val now=playedUs.get()
        if(now==Long.MIN_VALUE) return AmbientBeat()
        val epoch=generation.get()
        val last=points.lastOrNull { it.generation==epoch&&it.us<=now }
            ?: return AmbientBeat()
        val age=(now-last.us).coerceAtLeast(0L)
        if(age>250_000L) return AmbientBeat()
        return AmbientBeat(last.beat.loud&&age<=100_000L,
            last.beat.pulse*exp(-age/180_000f))
    }
}

/**
 * Original Candy implementation of the public audio-analysis technique documented by
 * Better Lyrics Shaders (audioGraph.ts / bassOnset.ts). Measure only the 40–150 Hz
 * Fourier bins of a 2048-sample window and use a short peak + adaptive bass onset.
 * No GPL source is copied. No BPM estimator and no inferred beat grid.
 */
internal class BassBandAnalyzer(val sampleRate: Int) {
    private val size=2048
    private val hop=maxOf(1,sampleRate/40)
    private val samples=FloatArray(size)
    private var cursor=0
    private var filled=0
    private var since=0
    private var peak=0f
    private val peaks=FloatArray(4)
    private var peakIndex=0
    private val bins=(maxOf(1,floor(40.0*size/sampleRate).toInt())..
        minOf(size/2-1,ceil(150.0*size/sampleRate).toInt())).toList()
    private val real=Array(bins.size){j->FloatArray(size){i->
        val window=.5-.5*cos(2*PI*i/(size-1))
        (window*cos(2*PI*bins[j]*i/size)*4/size).toFloat()
    }}
    private val imag=Array(bins.size){j->FloatArray(size){i->
        val window=.5-.5*cos(2*PI*i/(size-1))
        (window*sin(2*PI*bins[j]*i/size)*4/size).toFloat()
    }}
    private var energy=0f
    private val onset=AdaptiveBassPulse()

    fun push(sample: Float,absolutePeak: Float,us: Long,threshold: Float): AmbientBeat? {
        samples[cursor]=sample
        cursor=(cursor+1)%size
        filled=minOf(size,filled+1)
        peak=maxOf(peak,absolutePeak)
        if(++since<hop||filled<size) return null
        since=0
        peaks[peakIndex]=peak;peakIndex=(peakIndex+1)%peaks.size;peak=0f
        var measured=0f
        for(j in bins.indices) {
            var re=0f;var im=0f
            var pos=cursor
            for(i in 0 until size) {
                val v=samples[pos]
                re+=v*real[j][i];im+=v*imag[j][i]
                if(++pos==size) pos=0
            }
            val power=re*re+im*im
            if(power>=1e-7f) measured+=power
        }
        // An abrupt high-frequency transient can leak a tiny amount into low bins.
        // Require meaningful bass relative to the window's total energy, not just
        // a large ratio over an almost-zero bass baseline.
        var total=0f
        for(v in samples) total+=v*v
        total/=size
        if(measured<maxOf(1e-7f,total*.003f)) measured=0f
        energy=.3f*energy+.7f*measured
        return AmbientBeat(peaks.maxOrNull()!!>threshold,onset.observe(energy,us,threshold))
    }
}

/** Relative energy envelope with refractory interval and decaying pulse. */
internal class AdaptiveBassPulse {
    private var floorEnergy=0f
    private var previous=0f
    private var envelope=0f
    private var lastUs: Long?=null
    private var lastKickUs: Long?=null
    fun observe(power: Float,us: Long,threshold: Float): Float {
        val delta=((lastUs?.let { us-it } ?: 0L).coerceIn(0L,2_000_000L))/1_000_000f
        if(lastUs==null) floorEnergy=power
        lastUs=us
        envelope*=exp(-delta/.18f)
        val baseline=maxOf(floorEnergy,1e-7f)
        val ratio=power/baseline
        val trigger=1f+threshold
        val cooled=lastKickUs?.let { us-it>=150_000L } ?: true
        if(cooled&&power>1e-7f&&power>previous*1.015f&&ratio>trigger) {
            val strength=(ln(ratio/trigger)/ln(2.5f)).coerceIn(0f,1f)
            envelope=maxOf(envelope,.35f+.65f*strength)
            lastKickUs=us
        }
        floorEnergy+=(power-floorEnergy)*(1f-exp(-delta))
        previous=power
        return if(envelope<.01f) 0f else envelope.coerceIn(0f,1f)
    }
}
