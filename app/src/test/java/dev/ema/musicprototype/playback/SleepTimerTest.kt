package dev.ema.musicprototype.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    @Test fun timedDeadlineAndFadeUseElapsedTimeAndPauseBeforeRestoring() = runTest {
        val actions=mutableListOf<String>()
        val timer=SleepTimer(backgroundScope,{testScheduler.currentTime},
            {actions.add("pause")},{actions.add("boundary:$it")},{actions.add("gain:$it")})
        assertTrue(timer.start(5,true))
        runCurrent()
        assertEquals(300L,(timer.state as SleepTimerState.Timed).remainingSeconds)
        advanceTimeBy(269_000);runCurrent()
        assertTrue(actions.isEmpty())
        advanceTimeBy(16_000);runCurrent()
        assertEquals(.5f,actions.last().substringAfter("gain:").toFloat(),.004f)
        assertEquals(15L,(timer.state as SleepTimerState.Timed).remainingSeconds)
        advanceTimeBy(15_000);runCurrent()
        assertEquals(SleepTimerState.Off,timer.state)
        assertEquals(listOf("pause","gain:1.0"),actions.takeLast(2))
        assertEquals(1,actions.count{it=="pause"})
        advanceTimeBy(60_000);runCurrent()
        assertEquals(1,actions.count{it=="pause"})
    }

    @Test fun replacingOrCancellingDuringFadeRestoresGainAndInvalidatesOldDeadline() = runTest {
        val gains=mutableListOf<Float>()
        var pauses=0
        val timer=SleepTimer(backgroundScope,{testScheduler.currentTime},{pauses++},{},{gains.add(it)})
        timer.start(5,true)
        advanceTimeBy(285_000);runCurrent()
        assertEquals(.5f,gains.last(),.004f)
        assertFalse(timer.start(6,true))
        assertEquals(5,(timer.state as SleepTimerState.Timed).minutes)
        assertTrue(timer.start(10,false))
        assertEquals(1f,gains.last(),0f)
        advanceTimeBy(20_000);runCurrent()
        assertEquals(0,pauses)
        assertEquals(580L,(timer.state as SleepTimerState.Timed).remainingSeconds)
        timer.cancel()
        advanceTimeBy(600_000);runCurrent()
        assertEquals(0,pauses)
        assertEquals(SleepTimerState.Off,timer.state)
    }

    @Test fun trackBoundaryIsOneShotAndCancellingItDoesNotCancelATimedRequest() = runTest {
        val boundary=mutableListOf<Boolean>()
        var pauses=0
        val timer=SleepTimer(backgroundScope,{testScheduler.currentTime},{pauses++},{boundary.add(it)},{})
        timer.startAtTrackEnd()
        assertEquals(listOf(true),boundary)
        assertTrue(timer.finishTrack())
        assertFalse(timer.finishTrack())
        assertEquals(1,pauses)
        assertEquals(listOf(true,false),boundary)
        timer.startAtTrackEnd()
        timer.cancelTrackEnd()
        assertEquals(SleepTimerState.Off,timer.state)
        assertEquals(listOf(true,false,true,false),boundary)
        timer.start(15,false)
        timer.cancelTrackEnd()
        assertTrue(timer.state is SleepTimerState.Timed)
        assertFalse(timer.finishTrack())
        timer.cancel()
    }

    @Test fun lateResumeChecksMonotonicDeadlineRatherThanCountingTicks() = runTest {
        var elapsed=2_000L
        var pauses=0
        val timer=SleepTimer(backgroundScope,{elapsed},{pauses++},{},{})
        assertFalse(timer.start(0,false))
        assertFalse(timer.start(725,false))
        assertTrue(timer.start(5,false))
        assertFalse(timer.expireIfDue())
        elapsed+=300_001L
        assertTrue(timer.expireIfDue())
        assertFalse(timer.expireIfDue())
        assertEquals(SleepTimerState.Off,timer.state)
        assertEquals(1,pauses)
    }
}
