package io.github.xiaowu20245.nekopaint.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** 系统网络可用性变化；用于 Wi‑Fi/蜂窝切换后主动重建 WebSocket。 */
interface NetworkMonitor {
    val available: Flow<Unit>
}

class AndroidNetworkMonitor(context: Context) : NetworkMonitor {

    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override val available: Flow<Unit> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(Unit)
            }
        }
        val registered = runCatching {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        }.isSuccess
        if (!registered) {
            close()
            return@callbackFlow
        }
        awaitClose {
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
    }
}
