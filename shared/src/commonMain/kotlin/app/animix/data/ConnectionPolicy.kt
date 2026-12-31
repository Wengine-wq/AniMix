package app.animix.data

import app.animix.core.AppSettings
import app.animix.core.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** True on a metered connection (mobile data, hotspot). */
expect fun isNetworkMetered(): Boolean

internal data class DownloadNetwork(val mobile: Boolean, val metered: Boolean)
internal expect fun downloadNetworkChanges(): Flow<DownloadNetwork>
internal val DownloadSlots = 1..4

/**
 * «Умное соединение»: how hard the app may use the network right now.
 * Smart connection prefetches the next episode. Downloads use available connections independently.
 * Traffic saving on a metered network limits parallel downloads and starts playback at 720p at most.
 */
class ConnectionPolicy(private val settings: AppSettings) {
    private val smart: Boolean get() = settings.state.value.smartConnection

    /** Traffic saving applies only on a metered network, and only when the viewer keeps it on. */
    val savingTraffic: Boolean get() = settings.state.value.trafficSaver && isNetworkMetered()

    /** Resolve the next episode while the current one plays, so it starts at once. */
    val prefetch: Boolean get() = smart && !settings.state.value.batterySaver

    fun downloadParallelism(): Int = downloadParallelism(settings.state.value.batterySaver, savingTraffic)

    fun downloadSlots(scope: CoroutineScope) = downloadNetworkChanges().combine(settings.state) { network, preferences ->
        downloadSlotsFor(preferences, network)
    }.stateIn(scope, SharingStarted.Eagerly, 1)

    /** Highest playback quality to start with, in lines; null when there is no limit. */
    fun playbackCap(): Int? = if (savingTraffic) 720 else null
}

internal fun downloadSlotsFor(preferences: Settings, network: DownloadNetwork): Int = when {
    preferences.batterySaver || (preferences.trafficSaver && network.metered) -> 1
    network.mobile -> preferences.mobileDownloadSlots.coerceIn(DownloadSlots)
    else -> preferences.wifiDownloadSlots.coerceIn(DownloadSlots)
}

/** Wi-Fi and unrestricted mobile data can fetch four independent parts at once. */
internal fun downloadParallelism(batterySaver: Boolean, savingTraffic: Boolean): Int = when {
    batterySaver -> 1
    savingTraffic -> 2
    else -> 4
}
