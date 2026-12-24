package com.oratakashi.wwm.guard.domain.models

/** Device settings the ADB connection depends on, and up to Android 10 what the app needs instead. */
data class DeviceReadiness(
    val developerOptions: Boolean = false,
    /** Keeps `adbd`, and with it the daemon, alive when Wi-Fi drops. */
    val usbDebugging: Boolean = false,
    val wirelessDebugging: Boolean = false,
    /** Another number after every reconnect; `null` without Wi-Fi. */
    val wifiNetwork: Long? = null,
    /** The pairing code is typed into a notification. */
    val notifications: Boolean = false,
    /** Opens the game's folder up to Android 10. */
    val storage: Boolean = false,
    /** The app may ask Android when the game was on screen. */
    val usageAccess: Boolean = false,
    /** Battery saving leaves the app alone. */
    val unrestricted: Boolean = false,
) {
    val wifi get() = wifiNetwork != null
    val readyToPair get() = developerOptions && usbDebugging && wirelessDebugging && wifi && notifications
}
