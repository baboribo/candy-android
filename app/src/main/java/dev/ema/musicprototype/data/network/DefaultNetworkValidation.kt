package dev.ema.musicprototype.data.network

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf

internal enum class Validation { UNKNOWN, OFFLINE, ONLINE }

/** Revision changes on a real transition so a rapid offline/online pair can be conflated safely. */
internal data class NetworkValidation(val state: Validation, val revision: Long = 0L)

/**
 * The default network callback's events are serialized by the adapter. In particular, a late
 * loss of the old default must not invalidate its replacement. Register before seeding, and
 * ignore the initial snapshot if a callback already established the state.
 */
internal class DefaultNetworkValidation<N : Any>(private val emit: (NetworkValidation) -> Unit) {
    private var current: N? = null
    private var callbackSeen = false
    private var last: Validation? = null
    private var revision = 0L

    private fun publish(state: Validation) {
        if (state == last) return
        last = state
        emit(NetworkValidation(state, ++revision))
    }

    fun seed(network: N?, validated: Boolean) {
        if (callbackSeen) return
        current = network
        publish(if (network != null && validated) Validation.ONLINE else Validation.OFFLINE)
    }

    fun snapshotUnavailable() {
        if (!callbackSeen) publish(Validation.UNKNOWN)
    }

    fun available(network: N) {
        callbackSeen = true
        // A registered callback also announces the same default as the initial snapshot.
        if (current == network) return
        current = network
        // API 31+: onCapabilitiesChanged follows onAvailable. Do not assume internet here.
        publish(Validation.OFFLINE)
    }

    fun capabilities(network: N, validated: Boolean) {
        if (current != network) return
        callbackSeen = true
        publish(if (validated) Validation.ONLINE else Validation.OFFLINE)
    }

    fun lost(network: N) {
        if (current != network) return
        callbackSeen = true
        current = null
        publish(Validation.OFFLINE)
    }
}

/** One callback for the active collector; never polls or performs synchronous queries in callbacks. */
internal fun ConnectivityManager?.defaultNetworkValidation(): Flow<NetworkValidation> {
    val manager = this ?: return flowOf(NetworkValidation(Validation.UNKNOWN))
    return callbackFlow {
        val lock = Any()
        val tracker = DefaultNetworkValidation<Network> { trySend(it) }
        fun NetworkCapabilities?.validated() =
            this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(lock) { tracker.available(network) }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                synchronized(lock) { tracker.capabilities(network, networkCapabilities.validated()) }
            }

            override fun onLost(network: Network) {
                synchronized(lock) { tracker.lost(network) }
            }
        }
        try {
            manager.registerDefaultNetworkCallback(callback)
        } catch (_: RuntimeException) {
            // If monitoring is unavailable, keep the original foreground refresh behavior.
            trySend(NetworkValidation(Validation.UNKNOWN))
            close()
            return@callbackFlow
        }
        try {
            val network = manager.activeNetwork
            val validated = network?.let { manager.getNetworkCapabilities(it) }.validated()
            synchronized(lock) { tracker.seed(network, validated) }
        } catch (_: RuntimeException) {
            synchronized(lock) { tracker.snapshotUnavailable() }
        }
        awaitClose {
            // Registration succeeded; cancellation (background/sign-out) always unregisters.
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
    }.buffer(Channel.CONFLATED)
}
