package com.oratakashi.wwm.guard.presentation.setup

import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness

/**
 * One step of the setup.
 *
 * @param localText the text up to Android 10, where it differs
 * @param required nothing after it works without it
 */
enum class SetupPage(val title: Int, val text: Int, val localText: Int = text, val required: Boolean = true) {
    Welcome(R.string.setup_title, R.string.setup_intro, R.string.setup_local_intro),
    Risk(R.string.setup_risk_title, R.string.setup_risk_text, R.string.setup_local_risk),
    Notifications(R.string.setup_notifications_title, R.string.setup_notifications_text),
    Wifi(R.string.setup_wifi_title, R.string.setup_wifi_text),
    Developer(R.string.setup_developer_title, R.string.setup_developer_text),
    Usb(R.string.setup_usb_title, R.string.setup_usb_text),
    Wireless(R.string.setup_wireless_title, R.string.setup_wireless_text),
    Pair(R.string.setup_pair_title, R.string.setup_pair_text),
    Storage(R.string.setup_storage_title, R.string.setup_storage_text),
    Usage(R.string.setup_usage_title, R.string.setup_usage_text, required = false),
    Battery(R.string.setup_battery_title, R.string.setup_battery_text, required = false);

    /** There is only something to read. */
    val informs get() = this == Welcome || this == Risk

    fun done(d: DeviceReadiness) = when (this) {
        Welcome, Risk -> true
        Notifications -> d.notifications
        Wifi -> d.wifi
        Developer -> d.developerOptions
        Usb -> d.usbDebugging
        Wireless -> d.wirelessDebugging
        // The setup is gone once this is done.
        Pair -> false
        Storage -> d.storage
        Usage -> d.usageAccess
        Battery -> d.unrestricted
    }

    companion object {
        val ADB = listOf(Welcome, Risk, Notifications, Wifi, Developer, Usb, Wireless, Pair)

        /** Up to Android 10: no ADB, only permissions. */
        val LOCAL = listOf(Welcome, Risk, Storage, Usage, Battery)

        /** The first step that holds up the others, or the last one. */
        fun blocking(pages: List<SetupPage>, d: DeviceReadiness): Int =
            pages.indexOfFirst { it.required && !it.done(d) }.takeIf { it >= 0 } ?: pages.lastIndex

        /** Who did it before does not need the introduction again. */
        fun start(pages: List<SetupPage>, d: DeviceReadiness, lost: Boolean): Int = if (lost) blocking(pages, d) else 0

        /** How many pages can be opened. Never throws the user off the page [current]. */
        fun reachable(pages: List<SetupPage>, d: DeviceReadiness, current: Int): Int = maxOf(blocking(pages, d), current) + 1
    }
}
