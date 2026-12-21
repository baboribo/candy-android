package dev.ema.musicprototype.app

import dev.ema.musicprototype.data.network.NetworkValidation
import dev.ema.musicprototype.data.network.Validation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LikedSongsRefreshTest {
    @Test fun startsOnceOnOnlineAndRestartsAfterDisconnectWithoutLeavingScreen() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        var requests = 0
        backgroundScope.launch {
            refreshLikesOnConnectivity(network) { requests++; LikedRefreshResult.COMPLETE }
        }
        runCurrent()
        assertEquals(1, requests)
        network.value = NetworkValidation(Validation.ONLINE, 1)
        runCurrent()
        assertEquals(1, requests)
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        assertEquals(2, requests)
    }

    @Test fun offlineEntryDefersUntilValidated() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.OFFLINE, 1))
        var requests = 0
        backgroundScope.launch {
            refreshLikesOnConnectivity(network) { requests++; LikedRefreshResult.COMPLETE }
        }
        runCurrent()
        assertEquals(0, requests)
        network.value = NetworkValidation(Validation.ONLINE, 2)
        runCurrent()
        assertEquals(1, requests)
    }

    @Test fun aConflatedOfflineOnlineTransitionStillRestartsTheScan() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        val events = mutableListOf<String>()
        var count = 0
        val job = backgroundScope.launch {
            refreshLikesOnConnectivity(network) {
                val request = ++count
                events += "start$request"
                try {
                    awaitCancellation()
                } finally {
                    events += "cancel$request"
                }
            }
        }
        runCurrent()
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        assertEquals(listOf("start1", "cancel1", "start2"), events)
        job.cancel()
        runCurrent()
        assertEquals(listOf("start1", "cancel1", "start2", "cancel2"), events)
    }

    @Test fun lossCancelsAnInFlightScanBeforeTheNextOne() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        var running = 0
        var starts = 0
        backgroundScope.launch {
            refreshLikesOnConnectivity(network) {
                starts++
                running++
                try { awaitCancellation() } finally { running-- }
            }
        }
        runCurrent()
        assertEquals(1, running)
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        assertEquals(0, running)
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        assertEquals(1, running)
        assertEquals(2, starts)
    }

    @Test fun validatedTransportFailureGetsOnlyOneDelayedRetry() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        var requests = 0
        backgroundScope.launch {
            refreshLikesOnConnectivity(network) { requests++; LikedRefreshResult.RETRYABLE }
        }
        runCurrent()
        assertEquals(1, requests)
        advanceTimeBy(LIKED_REFRESH_RETRY_MS)
        runCurrent()
        assertEquals(2, requests)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(2, requests)
    }

    @Test fun disconnectCancelsBackoffAndReconnectStartsItsOwnAttempt() = runTest {
        val network = MutableStateFlow(NetworkValidation(Validation.ONLINE, 1))
        var requests = 0
        backgroundScope.launch {
            refreshLikesOnConnectivity(network) {
                requests++
                if (requests == 1) LikedRefreshResult.RETRYABLE else LikedRefreshResult.COMPLETE
            }
        }
        runCurrent()
        network.value = NetworkValidation(Validation.OFFLINE, 2)
        runCurrent()
        advanceTimeBy(LIKED_REFRESH_RETRY_MS * 2)
        runCurrent()
        assertEquals(1, requests)
        network.value = NetworkValidation(Validation.ONLINE, 3)
        runCurrent()
        assertEquals(2, requests)
    }

    @Test fun missingMonitorFallsBackWithoutRetryingAStoppedResult() = runTest {
        var requests = 0
        refreshLikesOnConnectivity(flowOf(NetworkValidation(Validation.UNKNOWN))) {
            requests++
            LikedRefreshResult.STOPPED
        }
        assertEquals(1, requests)
    }
}
