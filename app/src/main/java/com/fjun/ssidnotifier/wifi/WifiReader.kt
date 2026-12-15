package com.fjun.ssidnotifier.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import com.fjun.ssidnotifier.system.SystemStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What the app can see of a Wi-Fi connection. */
data class WifiReading(
    /** The Wi-Fi network, or null when not connected to Wi-Fi. */
    val network: Network?,
    /** The network name without quotes, or null when Android hides it. */
    val ssid: String?,
    val bssid: String?,
    /** Android has checked that the network actually reaches the internet. */
    val validated: Boolean,
    /** Why [ssid] is null, when connected. */
    val unknownReason: String?,
) {
    val connected: Boolean get() = network != null

    companion object {
        val NotConnected = WifiReading(null, null, null, false, null)
    }
}

/**
 * Reads the Wi-Fi name from a network callback registered with FLAG_INCLUDE_LOCATION_INFO.
 * Android hides the SSID from getNetworkCapabilities() for apps targeting API 31+, and
 * WifiManager.getConnectionInfo() is deprecated, so this is the supported way.
 */
class WifiReader(private val context: Context) {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    /** Every Wi-Fi network and its latest capabilities, updated as they change. */
    fun observeNetworks(): Flow<Map<Network, NetworkCapabilities>> = callbackFlow {
        // Callbacks arrive one at a time on the ConnectivityThread.
        val networks = LinkedHashMap<Network, NetworkCapabilities>()
        val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                networks[network] = capabilities
                trySend(networks.toMap())
            }

            override fun onLost(network: Network) {
                networks.remove(network)
                trySend(networks.toMap())
            }
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)
        awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
    }

    /** The current Wi-Fi connection, for showing in the UI. */
    fun toReading(networks: Map<Network, NetworkCapabilities>, target: Network? = null): WifiReading {
        val entry = pick(networks, target) ?: return WifiReading.NotConnected
        val (network, capabilities) = entry
        val info = capabilities.transportInfo as? WifiInfo
        val ssid = Ssid.normalize(info?.ssid)
        return WifiReading(
            network = network,
            ssid = ssid,
            bssid = info?.bssid?.takeUnless { it == REDACTED_BSSID },
            validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            unknownReason = if (ssid == null) SystemStatus.ssidUnknownReason(context) else null,
        )
    }

    /**
     * Reads [target] (or the current Wi-Fi network when null). Waits up to [maxWait] for the name
     * to be known and the network to be validated, and returns what it has when time runs out.
     * Returns quickly with [WifiReading.NotConnected] when there is no such network.
     */
    suspend fun read(target: Network?, maxWait: Duration): WifiReading = coroutineScope {
        val state = MutableStateFlow<Map<Network, NetworkCapabilities>?>(null)
        val collector = launch { observeNetworks().collect { state.value = it } }
        try {
            // Android reports existing networks right after registration.
            val appeared = withTimeoutOrNull(APPEAR_TIMEOUT) {
                state.first { networks -> networks != null && pick(networks, target) != null }
            } != null
            if (appeared) {
                withTimeoutOrNull(maxWait - APPEAR_TIMEOUT) {
                    state.first { networks ->
                        val capabilities = networks?.let { pick(it, target) }?.second
                        capabilities == null || isComplete(capabilities)
                    }
                }
            }
            toReading(state.value.orEmpty(), target)
        } finally {
            collector.cancel()
        }
    }

    private fun pick(
        networks: Map<Network, NetworkCapabilities>,
        target: Network?,
    ): Pair<Network, NetworkCapabilities>? {
        if (target != null) return networks[target]?.let { target to it }
        val validated = networks.entries.firstOrNull {
            it.value.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        return (validated ?: networks.entries.firstOrNull())?.toPair()
    }

    private fun isComplete(capabilities: NetworkCapabilities): Boolean =
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            Ssid.normalize((capabilities.transportInfo as? WifiInfo)?.ssid) != null

    private companion object {
        val APPEAR_TIMEOUT = 3.seconds
        const val REDACTED_BSSID = "02:00:00:00:00:00"
    }
}
