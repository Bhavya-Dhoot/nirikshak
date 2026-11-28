package app.nirikshak.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Validated-internet state of the default network, plus a "regained" signal carrying how long we were offline. */
class Connectivity(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val _online = MutableStateFlow(currentlyOnline())
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _regained = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    /** Emits the offline duration in ms each time connectivity comes back. */
    val regained: SharedFlow<Long> = _regained.asSharedFlow()

    private var offlineSince: Long? = if (_online.value) null else SystemClock.elapsedRealtime()

    init {
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                set(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }

            override fun onLost(network: Network) = set(false)
        })
    }

    @Synchronized
    private fun set(on: Boolean) {
        if (on == _online.value) return
        val now = SystemClock.elapsedRealtime()
        if (on) {
            val since = offlineSince
            offlineSince = null
            _online.value = true
            if (since != null) _regained.tryEmit(now - since)
        } else {
            offlineSince = now
            _online.value = false
        }
    }

    private fun currentlyOnline(): Boolean {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
