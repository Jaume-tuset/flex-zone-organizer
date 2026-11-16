package com.flexzone.organizer.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.flexzone.organizer.domain.model.NetworkState
import com.flexzone.organizer.domain.repository.NetworkMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Reads connectivity from the OS. ONLINE requires INTERNET + VALIDATED capabilities,
 * i.e. Android itself confirmed internet reachability. No requests are made by the app.
 */
class AndroidNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) : NetworkMonitor {

    override val networkState: Flow<NetworkState> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            trySend(NetworkState.OFFLINE)
            awaitClose { }
            return@callbackFlow
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.toNetworkState())
            }

            override fun onLost(network: Network) {
                trySend(NetworkState.OFFLINE)
            }
        }

        trySend(cm.getNetworkCapabilities(cm.activeNetwork).toNetworkState())
        cm.registerDefaultNetworkCallback(callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()
}

internal fun NetworkCapabilities?.toNetworkState(): NetworkState =
    if (this != null &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    ) {
        NetworkState.ONLINE
    } else {
        NetworkState.OFFLINE
    }
