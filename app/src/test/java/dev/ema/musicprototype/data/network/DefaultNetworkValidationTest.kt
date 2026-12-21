package dev.ema.musicprototype.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultNetworkValidationTest {
    @Test fun initialOnlineAndCallbackForTheSameDefaultEmitOnce() {
        val events = mutableListOf<NetworkValidation>()
        val tracker = DefaultNetworkValidation<String> { events += it }
        tracker.seed("wifi", true)
        tracker.available("wifi")
        tracker.capabilities("wifi", true)
        tracker.capabilities("wifi", true)
        assertEquals(listOf(NetworkValidation(Validation.ONLINE, 1)), events)
    }

    @Test fun callbackBeforeInitialSnapshotWins() {
        val events = mutableListOf<NetworkValidation>()
        val tracker = DefaultNetworkValidation<String> { events += it }
        tracker.available("cell")
        tracker.capabilities("cell", true)
        tracker.seed("wifi", false)
        tracker.lost("wifi")
        assertEquals(listOf(Validation.OFFLINE, Validation.ONLINE), events.map { it.state })
    }

    @Test fun handoffIgnoresLateLossAndCapabilitiesOfPreviousNetwork() {
        val events = mutableListOf<NetworkValidation>()
        val tracker = DefaultNetworkValidation<String> { events += it }
        tracker.seed("wifi", true)
        tracker.available("cell")
        tracker.capabilities("cell", true)
        tracker.lost("wifi")
        tracker.capabilities("wifi", false)
        assertEquals(listOf(Validation.ONLINE, Validation.OFFLINE, Validation.ONLINE), events.map { it.state })
        assertEquals(listOf(1L, 2L, 3L), events.map { it.revision })
    }

    @Test fun lossAndRevalidationOfSameNetworkAreDifferentEpochs() {
        val events = mutableListOf<NetworkValidation>()
        val tracker = DefaultNetworkValidation<String> { events += it }
        tracker.seed("wifi", true)
        tracker.capabilities("wifi", false)
        tracker.capabilities("wifi", false)
        tracker.capabilities("wifi", true)
        tracker.lost("wifi")
        tracker.lost("wifi")
        tracker.available("wifi")
        tracker.capabilities("wifi", true)
        assertEquals(listOf(Validation.ONLINE, Validation.OFFLINE, Validation.ONLINE, Validation.OFFLINE, Validation.ONLINE),
            events.map { it.state })
        assertEquals((1L..5L).toList(), events.map { it.revision })
    }

    @Test fun unavailableSnapshotAllowsFallbackThenRealCallbacksTakeOver() {
        val events = mutableListOf<NetworkValidation>()
        val tracker = DefaultNetworkValidation<String> { events += it }
        tracker.snapshotUnavailable()
        tracker.available("wifi")
        tracker.capabilities("wifi", true)
        tracker.snapshotUnavailable()
        assertEquals(listOf(Validation.UNKNOWN, Validation.OFFLINE, Validation.ONLINE), events.map { it.state })
    }
}
