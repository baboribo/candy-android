package dev.ema.musicprototype.app

import dev.ema.musicprototype.data.network.NetworkValidation
import dev.ema.musicprototype.data.network.Validation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal enum class LikedRefreshResult { COMPLETE, STOPPED, RETRYABLE }

internal const val LIKED_REFRESH_RETRY_MS = 2_000L

/**
 * Owned by the signed-in, resumed shell. Losing validation cancels the entire scan, and a new
 * validated epoch restarts at the first page (not a stale continuation). Only one scan at a time.
 * An unavailable observer still permits a foreground attempt. If a transport fails despite
 * validation, allow one delayed retry, never an unbounded polling loop or a retry of account writes.
 */
internal suspend fun refreshLikesOnConnectivity(
    network: Flow<NetworkValidation>,
    refresh: suspend () -> LikedRefreshResult,
) {
    network.distinctUntilChanged().collectLatest { observed ->
        if (observed.state == Validation.OFFLINE) return@collectLatest
        if (refresh() == LikedRefreshResult.RETRYABLE) {
            delay(LIKED_REFRESH_RETRY_MS)
            refresh()
        }
    }
}
