package app.cliptiffin

import android.content.Context
import android.net.ConnectivityManager
import app.cliptiffin.core.AndroidNetworkMonitor
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.SystemClock
import kotlinx.coroutines.Dispatchers

/** Builds the objects the app shares. Workers and screens get them from ClipTiffinApp.container. */
class AppContainer(context: Context) {

    val dispatchers = AppDispatchers(main = Dispatchers.Main, io = Dispatchers.IO, default = Dispatchers.Default)

    val clock: Clock = SystemClock

    val network: NetworkMonitor by lazy {
        AndroidNetworkMonitor(context.getSystemService(ConnectivityManager::class.java))
    }
}
