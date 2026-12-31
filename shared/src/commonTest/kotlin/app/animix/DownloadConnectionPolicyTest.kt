package app.animix

import app.animix.core.Settings
import app.animix.core.SettingsPreferences
import app.animix.data.DownloadNetwork
import app.animix.data.downloadSlotsFor
import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadConnectionPolicyTest {
    @Test fun keepsSeparateLimitsAndRespectsMeteredAndBatterySaving() {
        val saved = Settings(wifiDownloadSlots = 4, mobileDownloadSlots = 3)
        val settings = SettingsPreferences.decode(SettingsPreferences.encode(saved))
        val wifi = DownloadNetwork(mobile = false, metered = false)
        val mobile = DownloadNetwork(mobile = true, metered = true)
        assertEquals(4, downloadSlotsFor(settings, wifi))
        assertEquals(1, downloadSlotsFor(settings, mobile))
        assertEquals(3, downloadSlotsFor(settings.copy(trafficSaver = false), mobile))
        assertEquals(4, downloadSlotsFor(settings.copy(trafficSaver = false), wifi.copy(metered = true)))
        assertEquals(1, downloadSlotsFor(settings.copy(batterySaver = true), wifi))
    }
}
