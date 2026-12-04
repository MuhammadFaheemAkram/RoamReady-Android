package co.bitfuse.roamready.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The REAL online/offline state (7A), replacing v1's FakeNetworkMonitor
 * (always online unless a test said otherwise). The offline banner, the
 * Sync all button and the repositories read it.
 *
 * ConnectivityManager calls us back whenever a network appears or goes;
 * callbackFlow turns those callbacks into a Flow<Boolean>, and awaitClose
 * unregisters the callback when nobody collects any more (no leak).
 *
 * "Online" = some network has NET_CAPABILITY_INTERNET. It doesn't promise
 * the API answers (a captive Wi-Fi portal, a server that's down): the sync
 * still handles those as errors and retries.
 */
@Singleton
class ConnectivityNetworkMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : NetworkMonitor {

    override val isOnline: Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val online = mutableSetOf<Network>()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(online) { online += network }
                trySend(true)
            }

            override fun onLost(network: Network) {
                val stillOnline = synchronized(online) {
                    online -= network
                    online.isNotEmpty()
                }
                trySend(stillOnline)
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        manager.registerNetworkCallback(request, callback)
        trySend(manager.isCurrentlyOnline()) // the state right now, before any callback

        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged().conflate()

    private fun ConnectivityManager.isCurrentlyOnline(): Boolean {
        val capabilities = getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
