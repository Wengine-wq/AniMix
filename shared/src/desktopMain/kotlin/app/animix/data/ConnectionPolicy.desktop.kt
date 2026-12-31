package app.animix.data

import kotlinx.coroutines.flow.flowOf

actual fun isNetworkMetered(): Boolean = false

internal actual fun downloadNetworkChanges() = flowOf(DownloadNetwork(mobile = false, metered = false))
