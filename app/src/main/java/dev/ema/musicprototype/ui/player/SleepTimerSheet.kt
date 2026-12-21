package dev.ema.musicprototype.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.playback.SleepTimer
import dev.ema.musicprototype.playback.SleepTimerState
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun timerStatus(state: SleepTimerState): String = when(state) {
    SleepTimerState.Off -> stringResource(R.string.sleep_timer_off)
    SleepTimerState.TrackEnd -> stringResource(R.string.sleep_timer_track_active)
    is SleepTimerState.Timed -> {
        val s=state.remainingSeconds
        val text=if(s>=3600) String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,(s/60)%60,s%60)
            else String.format(Locale.ROOT,"%02d:%02d",s/60,s%60)
        stringResource(R.string.sleep_timer_remaining,text)
    }
}

@Composable
private fun durationLabel(minutes: Int): String = when {
    minutes<60 -> stringResource(R.string.sleep_timer_minutes,minutes)
    minutes%60==0 -> stringResource(R.string.sleep_timer_hours,minutes/60)
    else -> stringResource(R.string.sleep_timer_hours_minutes,minutes/60,minutes%60)
}

@Composable
internal fun SleepTimerButton(player: PlayerModel,onClick: ()->Unit,inQueue: Boolean=false) {
    val state=player.sleepTimer.state
    val active=state!=SleepTimerState.Off
    val status=timerStatus(state)
    AppIconButton(AppIcons.Timer,stringResource(if(inQueue) R.string.queue_sleep_timer else R.string.sleep_timer),onClick,
        Modifier.testTag(if(inQueue) "queue-sleep-timer" else "player-sleep-timer")
            .background(if(active) AppColors.bgRaisedTranslucent else Color.Transparent,Radius.full)
            .semantics { stateDescription=status },enabled=player.currentTrack!=null,
        tint=if(active) AppColors.accent else AppColors.ambientMuted)
}

/** Global timer sheet; the draft selection is local, the armed timer belongs to PlayerModel.
 * Opening or dismissing the sheet does not modify an active request.
 */
@Composable
internal fun SleepTimerSheet(player: PlayerModel,close: ()->Unit) {
    val state=player.sleepTimer.state
    val settings=LocalGraph.current.settings
    val timed=state as? SleepTimerState.Timed
    var minutes by rememberSaveable { mutableIntStateOf(timed?.minutes ?: 30) }
    var endTrack by rememberSaveable { mutableStateOf(state==SleepTimerState.TrackEnd) }
    var custom by rememberSaveable { mutableStateOf(timed!=null&&timed.minutes !in SleepTimer.PRESETS) }
    var fade by rememberSaveable { mutableStateOf(timed?.fade ?: settings.sleepTimerFadeOut.value) }
    val active=state!=SleepTimerState.Off
    AppActionSheet(close,contentInset=0.dp,tagPrefix="sleep-timer-sheet") { closing,dismiss ->
        AppSheetHeading(stringResource(R.string.sleep_timer))
        Column(Modifier.fillMaxWidth().padding(horizontal=SheetMetrics.contentPadding,vertical=Space.s),
            verticalArrangement=Arrangement.spacedBy(Space.s)) {
            if(active) {
                Text(stringResource(R.string.sleep_timer_active),style=AppType.label,color=AppColors.textSecondary)
                Text(timerStatus(state),Modifier.testTag("sleep-timer-status"),style=AppType.titleL,color=AppColors.textPrimary)
                if(timed?.fade==true) Text(stringResource(R.string.sleep_timer_fade_active),style=AppType.bodyS,color=AppColors.textSecondary)
                AppOutlineButton(stringResource(R.string.sleep_timer_cancel),{
                    if(!closing) { player.sleepTimer.cancel(); dismiss{} }
                },Modifier.fillMaxWidth().testTag("sleep-timer-cancel"),enabled=!closing)
            }
            Text(stringResource(R.string.sleep_timer_duration),style=AppType.titleS)
            FlowRow(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.spacedBy(Space.s),
                verticalArrangement=Arrangement.spacedBy(Space.s)) {
                for(preset in SleepTimer.PRESETS) {
                    AppChip(stringResource(R.string.sleep_timer_minutes,preset),!endTrack&&!custom&&minutes==preset,
                        { minutes=preset;custom=false;endTrack=false },Modifier.testTag("sleep-preset-$preset"),enabled=!closing)
                }
                AppChip(stringResource(R.string.sleep_timer_custom),!endTrack&&custom,
                    { custom=true;endTrack=false },Modifier.testTag("sleep-custom"),enabled=!closing)
                AppChip(stringResource(R.string.sleep_timer_track_end),endTrack,
                    { endTrack=true },Modifier.testTag("sleep-track-end"),enabled=!closing)
            }
            if(custom&&!endTrack) AppValueSlider(stringResource(R.string.sleep_timer_custom),
                stringResource(R.string.sleep_timer_custom_help),durationLabel(minutes),minutes.toFloat(),
                SleepTimer.MIN_MINUTES.toFloat()..SleepTimer.MAX_MINUTES.toFloat(),
                { minutes=((it/SleepTimer.STEP_MINUTES).roundToInt()*SleepTimer.STEP_MINUTES)
                    .coerceIn(SleepTimer.MIN_MINUTES,SleepTimer.MAX_MINUTES) },enabled=!closing)
            if(endTrack) Text(stringResource(R.string.sleep_timer_end_help),style=AppType.bodyS,color=AppColors.textSecondary)
        }
        if(!endTrack) {
            AppSheetSwitchRow(stringResource(R.string.sleep_timer_fade),fade,!closing){fade=it}
            Text(stringResource(R.string.sleep_timer_fade_help),
                Modifier.padding(horizontal=SheetMetrics.contentPadding),style=AppType.bodyS,color=AppColors.textSecondary)
        }
        Column(Modifier.fillMaxWidth().padding(SheetMetrics.contentPadding),verticalArrangement=Arrangement.spacedBy(Space.s)) {
            Text(stringResource(R.string.sleep_timer_background_help),style=AppType.bodyS,color=AppColors.textSecondary)
            AppButton(stringResource(if(active) R.string.sleep_timer_change else R.string.sleep_timer_start),{
                if(!closing) {
                    val started=if(endTrack) player.sleepAfterTrack() else player.startSleepTimer(minutes,fade)
                    if(started) {
                        if(!endTrack) settings.sleepTimerFadeOut.value=fade
                        dismiss{}
                    }
                }
            },Modifier.fillMaxWidth().testTag("sleep-timer-start"),enabled=!closing&&player.currentTrack!=null)
        }
    }
}
