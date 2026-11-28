package app.animix.data.link

import android.content.Context
import android.net.wifi.WifiManager
import app.animix.core.AndroidPlatform

/** Wi-Fi drivers drop broadcast datagrams to save power; the lock keeps them while AniMix is open. */
internal actual fun holdDiscoveryLock(): () -> Unit {
    val wifi = runCatching { AndroidPlatform.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager }.getOrNull()
        ?: return {}
    val lock = runCatching { wifi.createMulticastLock("AniMix Horizon Link").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        ?: return {}
    return { runCatching { if (lock.isHeld) lock.release() } }
}

/** Android 17 asks before an app may talk to devices on the local network; earlier versions allow it. */
@androidx.compose.runtime.Composable
internal actual fun rememberLocalNetworkRequest(): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(context) {
        {
            val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.firstOrNull { it is android.app.Activity } as? android.app.Activity
            val permission = "android.permission.ACCESS_LOCAL_NETWORK"
            if (activity != null && android.os.Build.VERSION.SDK_INT >= 37 &&
                activity.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) activity.requestPermissions(arrayOf(permission), 0x42)
        }
    }
}
