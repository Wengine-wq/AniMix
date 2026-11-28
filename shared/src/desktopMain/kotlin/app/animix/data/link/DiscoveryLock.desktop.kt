package app.animix.data.link

internal actual fun holdDiscoveryLock(): () -> Unit = {}

@androidx.compose.runtime.Composable
internal actual fun rememberLocalNetworkRequest(): () -> Unit = {}
