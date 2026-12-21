package dev.ema.musicprototype.playback

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal sealed interface SleepTimerState {
    data object Off : SleepTimerState
    data class Timed(val minutes: Int, val deadlineMs: Long, val remainingSeconds: Long,
        val fade: Boolean) : SleepTimerState
    data object TrackEnd : SleepTimerState
}

/** Owned by the process-lifetime PlayerModel, not a composable or an Activity.
 * Deadline is elapsed realtime, not wall clock; no alarm or system volume permission.
 * All methods and callbacks run on the model's main scope. An active request is not
 * persisted across process death or sign-out. The fade preference alone is persisted.
 */
internal class SleepTimer(
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val pausePlayback: () -> Unit,
    private val pauseAtTrackEnd: (Boolean) -> Unit,
    private val applyGain: (Float) -> Unit,
) {
    var state by mutableStateOf<SleepTimerState>(SleepTimerState.Off)
        private set
    private var job: Job? = null
    private var generation = 0L
    private var gain = 1f

    fun start(minutes: Int, fade: Boolean): Boolean {
        if(minutes !in MIN_MINUTES..MAX_MINUTES || minutes % STEP_MINUTES != 0) return false
        cancel()
        val request = ++generation
        val deadline = now() + minutes * 60_000L
        state = SleepTimerState.Timed(minutes, deadline, minutes * 60L, fade)
        job = scope.launch {
            while(request == generation) {
                val remaining = (deadline - now()).coerceAtLeast(0L)
                if(remaining == 0L) {
                    finish()
                    return@launch
                }
                val next = SleepTimerState.Timed(minutes,deadline,(remaining + 999L)/1000L,fade)
                if(state != next) state = next
                changeGain(if(fade) (remaining.toFloat()/FADE_MS).coerceIn(0f,1f) else 1f)
                val tick = if(fade && remaining <= FADE_MS) FADE_TICK_MS else DISPLAY_TICK_MS
                val untilFade = if(fade && remaining > FADE_MS) remaining - FADE_MS else remaining
                delay(minOf(tick,remaining,untilFade).coerceAtLeast(1L))
            }
        }
        return true
    }

    fun startAtTrackEnd() {
        cancel()
        state = SleepTimerState.TrackEnd
        pauseAtTrackEnd(true)
    }

    fun cancelTrackEnd() {
        if(state == SleepTimerState.TrackEnd) cancel()
    }

    /** Native boundary (including repeat-one), fixture clock or terminal queue end. */
    fun finishTrack(): Boolean {
        if(state != SleepTimerState.TrackEnd) return false
        finish()
        return true
    }

    /** In case a resumed playback event reaches the main loop before a delayed deadline job. */
    fun expireIfDue(): Boolean {
        val timer = state as? SleepTimerState.Timed ?: return false
        if(now() < timer.deadlineMs) return false
        finish()
        return true
    }

    fun cancel() {
        ++generation
        job?.cancel()
        job = null
        val old = state
        state = SleepTimerState.Off
        if(old == SleepTimerState.TrackEnd) pauseAtTrackEnd(false)
        changeGain(1f)
    }

    private fun finish() {
        // Pause first, then restore gain and disarm native pause. Never briefly turn
        // the volume back up while the timer's audio is still playing.
        pausePlayback()
        cancel()
    }

    private fun changeGain(value: Float) {
        if(gain == value) return
        gain = value
        applyGain(value)
    }

    companion object {
        val PRESETS = listOf(15,30,45,60)
        const val MIN_MINUTES = 5
        const val MAX_MINUTES = 720
        const val STEP_MINUTES = 5
        const val FADE_MS = 30_000L
        private const val DISPLAY_TICK_MS = 1_000L
        private const val FADE_TICK_MS = 100L
    }
}
