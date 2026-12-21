@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.player

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.description

// Pieces every player surface uses: the page-turn slide between songs, play/pause, and times.

/** What a player surface shows: the song and its place in the queue, so a change knows its direction. */
internal data class Showing(val track: Track, val index: Int)

/**
 * A song change slides like turning a page: to the next song, the old one leaves to the start
 * and the new one comes in from the end; back to an earlier song, the other way round.
 */
internal fun AnimatedContentTransitionScope<Showing>.queueSlide(): ContentTransform {
    val forward = targetState.index >= initialState.index
    return (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith
        (slideOutHorizontally { if (forward) -it else it } + fadeOut())
}

/** Play/pause, a filled circle. */
@Composable
internal fun PlayPauseButton(player: PlayerModel) {
    dev.ema.musicprototype.ui.components.AppFilledIconButton(
        if (player.isPlaying) AppIcons.Pause else AppIcons.Play,
        stringResource(if (player.isPlaying) R.string.pause else R.string.play),
        player::togglePlayPause,
        touchSize = dev.ema.musicprototype.ui.theme.Size.touch,
        iconSize = dev.ema.musicprototype.ui.theme.Size.icon,
    )
}


internal fun time(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}
