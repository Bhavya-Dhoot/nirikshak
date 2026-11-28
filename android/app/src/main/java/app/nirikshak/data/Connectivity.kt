package app.nirikshak.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Online = some non-VPN network has validated internet. A VPN (e.g. Tailscale) stays "validated" as the app's default
 * network even when Wi-Fi and mobile data are off, so the default network alone would never report offline.
 * Also emits a "regained" signal carrying how long we were offline.
 */
class Connectivity(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val _online = MutableStateFlow(currentlyOnline())
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _regained = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    /** Emits the offline duration in ms each time connectivity comes back. */
    val regained: SharedFlow<Long> = _regained.asSharedFlow()

    private var offlineSince: Long? = if (_online.value) null else SystemClock.elapsedRealtime()

    init {
        // ponytail: re-scan all networks on any change; a handful of networks, so the O(n) scan is free.
        val recheck = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = set(currentlyOnline())
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = set(currentlyOnline())
            override fun onLost(network: Network) {
                // The lost network can still be listed for a moment; exclude it, then re-check once it is gone.
                set(currentlyOnline(exclude = network))
                main.postDelayed({ set(currentlyOnline()) }, 1500)
            }
        }
        cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), recheck)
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

    @Suppress("DEPRECATION") // allNetworks is the simple way to see every network, including non-default ones
    private fun currentlyOnline(exclude: Network? = null): Boolean = cm.allNetworks.any { n ->
        if (n == exclude) return@any false
        val c = cm.getNetworkCapabilities(n) ?: return@any false
        !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
