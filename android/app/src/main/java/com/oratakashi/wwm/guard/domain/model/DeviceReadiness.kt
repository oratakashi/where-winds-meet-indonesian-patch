package com.oratakashi.wwm.guard.domain.model

/** Device settings the ADB connection depends on. */
data class DeviceReadiness(
    val developerOptions: Boolean = false,
    /** Keeps `adbd`, and with it the daemon, alive when Wi-Fi drops. */
    val usbDebugging: Boolean = false,
    val wirelessDebugging: Boolean = false,
    val wifi: Boolean = false,
    /** The pairing code is typed into a notification. */
    val notifications: Boolean = false,
) {
    val readyToPair get() = developerOptions && usbDebugging && wirelessDebugging && wifi && notifications
}
