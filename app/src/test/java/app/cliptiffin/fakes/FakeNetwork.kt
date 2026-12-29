package app.cliptiffin.fakes

import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import kotlinx.coroutines.flow.MutableStateFlow

class FakeNetwork(initial: NetworkState = NetworkState.UNMETERED) : NetworkMonitor {
    override val state = MutableStateFlow(initial)
}
