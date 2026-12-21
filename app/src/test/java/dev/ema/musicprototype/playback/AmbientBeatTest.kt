package dev.ema.musicprototype.playback

import dev.ema.musicprototype.ui.components.AmbientBeat
import dev.ema.musicprototype.ui.components.AmbientMotionClock
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.ui.components.AmbientTuning
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AmbientBeatTest {
    private fun signal(hz: Int): List<AmbientBeat> {
        val rate=48000
        val analyzer=BassBandAnalyzer(rate)
        val points=mutableListOf<AmbientBeat>()
        for(i in 0 until rate*2) {
            val t=i.toDouble()/rate
            val amplitude=if(t in .5.. .70 || t in 1.1..1.3) .95 else .02
            val value=(amplitude*sin(t*hz*2*PI)).toFloat()
            analyzer.push(value,kotlin.math.abs(value),i*1_000_000L/rate,.75f)?.let(points::add)
        }
        return points
    }

    @Test fun lowFrequencyOnsetsButNotHighToneLeakage() {
        val bass=signal(70)
        val high=signal(2000)
        assertTrue("bass onset",bass.maxOf{it.pulse}>.5f)
        assertTrue("no high tone bass onset",high.maxOf{it.pulse}<.1f)
        assertTrue("independent loudness",high.any{it.loud})
        assertTrue("release after silence",bass.last().pulse<.1f)
    }

    @Test fun steadyBassDoesNotProduceContinuousKicks() {
        val detector=AdaptiveBassPulse()
        repeat(120){i->
            assertEquals(0f,detector.observe(.05f,i*25_000L,.75f),.001f)
        }
        val pulse=detector.observe(.5f,3_000_000L,.75f)
        assertTrue(pulse>.5f)
        assertTrue(detector.observe(.5f,3_025_000L,.75f)<pulse)
    }

    @Test fun beatChangesShaderClockNotPlaybackSpeedAndPauseIsNeutral() {
        val settings=AmbientTuning().with(AmbientOption.ALBUM_BEAT_ZOOM,20f)
        val style=settings.style(false)
        val clock=AmbientMotionClock()
        val first=clock.update(0f,true,false,settings,style,AmbientBeat())
        val beat=clock.update(.1f,true,false,settings,style,AmbientBeat(true,1f))
        assertTrue(beat.time>first.time)
        assertTrue(beat.time<.5f)
        assertTrue(beat.scale>style.scale)
        val paused=clock.update(.2f,false,false,settings,style,AmbientBeat(true,1f))
        assertEquals(beat.time,paused.time,0f)
        assertEquals(style.scale,paused.scale,0f)
        val off=settings.with(AmbientOption.ALBUM_BEAT,0f)
        val neutral=clock.update(.3f,true,false,off,off.style(false),AmbientBeat(true,1f))
        assertEquals(style.scale,neutral.scale,.0001f)
    }
}
