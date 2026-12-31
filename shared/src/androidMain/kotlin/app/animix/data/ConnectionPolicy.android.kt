package app.animix.data

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import app.animix.core.AndroidPlatform
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

actual fun isNetworkMetered(): Boolean = runCatching {
    AndroidPlatform.context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
}.getOrDefault(false)

internal actual fun downloadNetworkChanges(): Flow<DownloadNetwork> = callbackFlow {
    val manager = AndroidPlatform.context.getSystemService(ConnectivityManager::class.java)
    val initial = manager?.getNetworkCapabilities(manager.activeNetwork)
    trySend(initial?.downloadNetwork() ?: DownloadNetwork(mobile = false, metered = true))
    if (manager == null) {
        close()
        return@callbackFlow
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.downloadNetwork())
        }

        override fun onLost(network: Network) {
            trySend(DownloadNetwork(mobile = false, metered = true))
        }
    }
    try {
        manager.registerDefaultNetworkCallback(callback)
    } catch (error: RuntimeException) {
        app.animix.core.AppLog.failure("Downloads", "network_monitor", error)
        close()
        return@callbackFlow
    }
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

private fun NetworkCapabilities.downloadNetwork(): DownloadNetwork {
    val metered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    val mobile = !hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
        (hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            (hasTransport(NetworkCapabilities.TRANSPORT_VPN) && metered))
    return DownloadNetwork(mobile, metered)
}
