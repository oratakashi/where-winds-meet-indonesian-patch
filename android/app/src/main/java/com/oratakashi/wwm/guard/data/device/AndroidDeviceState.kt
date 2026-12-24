package com.oratakashi.wwm.guard.data.device

import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository

internal class AndroidDeviceState(private val context: Context) : DeviceStateRepository {
    override fun read() = DeviceReadiness(
        developerOptions = isOn(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
        usbDebugging = isOn(Settings.Global.ADB_ENABLED),
        wirelessDebugging = isOn("adb_wifi_enabled"),
        wifiNetwork = wifiNetwork(),
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        storage = context.checkSelfPermission(WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED,
        usageAccess = context.hasUsageAccess(),
        unrestricted = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
    )

    private fun isOn(setting: String) = Settings.Global.getInt(context.contentResolver, setting, 0) != 0

    /** Any Wi-Fi counts, also behind a VPN or without internet. */
    @Suppress("DEPRECATION")
    private fun wifiNetwork(): Long? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }?.networkHandle
    }
}
