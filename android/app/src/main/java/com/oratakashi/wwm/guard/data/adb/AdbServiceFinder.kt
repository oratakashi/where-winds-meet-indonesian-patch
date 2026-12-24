package com.oratakashi.wwm.guard.data.adb

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Finds the ports of this device's own ADB services. They change every time. */
internal class AdbServiceFinder(private val nsd: NsdManager) {
    enum class Service(val type: String) {
        Pairing("_adb-tls-pairing._tcp"),
        Connect("_adb-tls-connect._tcp"),
    }

    fun port(service: Service): Flow<Int?> = callbackFlow {
        var current: String? = null
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) {
                close()
            }

            @Suppress("DEPRECATION") // Its successor needs Android 14.
            override fun onServiceFound(info: NsdServiceInfo) = nsd.resolveService(
                info,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, code: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        if (isOurs(info)) {
                            current = info.serviceName
                            trySend(info.port)
                        }
                    }
                },
            )

            override fun onServiceLost(info: NsdServiceInfo) {
                if (info.serviceName == current) {
                    current = null
                    trySend(null)
                }
            }
        }
        trySend(null)
        nsd.discoverServices(service.type, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }.distinctUntilChanged()

    /** Other devices on the Wi-Fi announce the same services. */
    @Suppress("DEPRECATION")
    private fun isOurs(info: NsdServiceInfo): Boolean {
        val host = info.host ?: return false
        val local = try {
            NetworkInterface.getNetworkInterfaces().asSequence().any { i -> i.inetAddresses.asSequence().any { it == host } }
        } catch (_: IOException) {
            false
        }
        return local && inUse(info.port)
    }

    /** An announcement can outlive its service. */
    private fun inUse(port: Int): Boolean = try {
        ServerSocket().use { it.bind(InetSocketAddress("127.0.0.1", port), 1) }
        false
    } catch (_: IOException) {
        true
    }
}
