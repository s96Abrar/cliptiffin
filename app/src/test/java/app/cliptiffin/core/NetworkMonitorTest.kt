package app.cliptiffin.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
class NetworkMonitorTest {

    private val connectivity = ApplicationProvider.getApplicationContext<Context>()
        .getSystemService(ConnectivityManager::class.java)
    private val shadow = shadowOf(connectivity)
    private val network = ShadowNetwork.newInstance(1)

    @Test
    fun `follows the network Android uses`() {
        shadow.setDefaultNetworkActive(false)
        shadow.setActiveNetworkInfo(null)
        val monitor = AndroidNetworkMonitor(connectivity)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)

        change(NET_CAPABILITY_VALIDATED, NET_CAPABILITY_NOT_METERED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.UNMETERED)

        change(NET_CAPABILITY_VALIDATED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.METERED)

        change(NET_CAPABILITY_NOT_METERED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)

        change(NET_CAPABILITY_VALIDATED)
        shadow.networkCallbacks.toList().forEach { it.onLost(network) }
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)
    }

    private fun change(vararg abilities: Int) {
        val capabilities: NetworkCapabilities = ShadowNetworkCapabilities.newInstance()
        abilities.forEach { shadowOf(capabilities).addCapability(it) }
        shadow.networkCallbacks.toList().forEach { it.onCapabilitiesChanged(network, capabilities) }
    }
}
