package dev.ema.musicprototype.ui.components

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.AppGraph
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.playback.PlayerModel
import kotlinx.coroutines.launch
import dev.ema.musicprototype.ui.AppSnackbarKind
import dev.ema.musicprototype.ui.showAppSnackbar

/** The same snackbar on both catalog pages and the full player. */
internal fun addQueueTrack(graph: AppGraph, snacks: SnackbarHostState, context: Context, track: Track, placement: PlayerModel.QueuePlacement) {
    graph.scope.launch {
        val result = graph.player.addToQueue(track, placement)
        val message = when (result) {
            PlayerModel.QueueAddResult.ADDED -> R.string.queue_added
            PlayerModel.QueueAddResult.DUPLICATE -> R.string.queue_duplicate
            PlayerModel.QueueAddResult.UNAVAILABLE -> R.string.queue_edit_unavailable
            PlayerModel.QueueAddResult.METADATA_UNAVAILABLE -> R.string.queue_metadata_unavailable
        }
        snacks.currentSnackbarData?.dismiss()
        snacks.showAppSnackbar(context.getString(message), kind = when (result) {
            PlayerModel.QueueAddResult.ADDED -> AppSnackbarKind.SUCCESS
            PlayerModel.QueueAddResult.DUPLICATE -> AppSnackbarKind.NORMAL
            else -> AppSnackbarKind.ERROR
        }, duration = SnackbarDuration.Short)
    }
}

internal fun removeQueueTrack(graph: AppGraph, snacks: SnackbarHostState, context: Context, id: String): Boolean {
    val removed = graph.player.removeUpcoming(id) ?: return false
    snacks.currentSnackbarData?.dismiss()
    graph.scope.launch {
        val result = snacks.showAppSnackbar(context.getString(R.string.queue_removed), kind = AppSnackbarKind.UNDO,
            actionLabel = context.getString(R.string.queue_undo), duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed && !graph.player.undoQueueRemoval(removed)) {
            snacks.showAppSnackbar(context.getString(R.string.queue_undo_unavailable), AppSnackbarKind.ERROR, duration = SnackbarDuration.Short)
        }
    }
    return true
}
