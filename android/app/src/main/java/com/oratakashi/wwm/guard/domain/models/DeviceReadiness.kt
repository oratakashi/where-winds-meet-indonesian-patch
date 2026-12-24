package com.oratakashi.wwm.guard.domain.models

/** Device settings the ADB connection depends on. */
data class DeviceReadiness(
    val developerOptions: Boolean = false,
    /** Keeps `adbd`, and with it the daemon, alive when Wi-Fi drops. */
    val usbDebugging: Boolean = false,
    val wirelessDebugging: Boolean = false,
    /** Another number after every reconnect; `null` without Wi-Fi. */
    val wifiNetwork: Long? = null,
    /** The pairing code is typed into a notification. */
    val notifications: Boolean = false,
) {
    val wifi get() = wifiNetwork != null
    val readyToPair get() = developerOptions && usbDebugging && wirelessDebugging && wifi && notifications
}
