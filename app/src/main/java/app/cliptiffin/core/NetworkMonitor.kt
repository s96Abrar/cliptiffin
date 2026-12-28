package app.cliptiffin.core

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class NetworkState { OFFLINE, METERED, UNMETERED }

interface NetworkMonitor {
    val state: StateFlow<NetworkState>
}

/** Follows the network Android uses by default. Lives as long as the app, so it is never unregistered. */
class AndroidNetworkMonitor(connectivity: ConnectivityManager) : NetworkMonitor {

    override val state = MutableStateFlow(
        connectivity.getNetworkCapabilities(connectivity.activeNetwork).toState(),
    )

    init {
        connectivity.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    state.value = capabilities.toState()
                }

                override fun onLost(network: Network) {
                    state.value = NetworkState.OFFLINE
                }
            },
        )
    }
}

/** A network counts only when Android has reached the internet through it, so a hotel login page is OFFLINE. */
private fun NetworkCapabilities?.toState(): NetworkState = when {
    this == null || !hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> NetworkState.OFFLINE
    hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> NetworkState.UNMETERED
    else -> NetworkState.METERED
}
