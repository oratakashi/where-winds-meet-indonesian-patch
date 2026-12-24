package com.oratakashi.wwm.guard.data.adb

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Finds the ports of this device's own ADB services. They change every time. */
internal class AdbServiceFinder(private val nsd: NsdManager) {
    enum class Service(val type: String) {
        Pairing("_adb-tls-pairing._tcp"),
        Connect("_adb-tls-connect._tcp"),
    }

    private val resolving = Mutex()

    fun port(service: Service): Flow<Int?> = callbackFlow {
        val current = AtomicReference<String?>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) {
                close()
            }

            override fun onServiceFound(info: NsdServiceInfo) {
                launch(Dispatchers.IO) {
                    val found = resolve(info)
                    if (found != null && isOurs(found)) {
                        current.set(found.serviceName)
                        trySend(found.port)
                    }
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                if (info.serviceName == current.get()) {
                    current.set(null)
                    trySend(null)
                }
            }
        }
        trySend(null)
        nsd.discoverServices(service.type, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }.distinctUntilChanged()

    /** Older Android versions resolve one service at a time, in the whole app. */
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? = resolving.withLock {
        // An announcement whose device is gone may never be answered.
        withTimeoutOrNull(RESOLVE_MS) {
            var answer = resolveOnce(info)
            while (answer.second == NsdManager.FAILURE_ALREADY_ACTIVE) {
                delay(PAUSE_MS)
                answer = resolveOnce(info)
            }
            answer.first
        }
    }

    /** The service, or why not. */
    @Suppress("DEPRECATION") // Its successor needs Android 14.
    private suspend fun resolveOnce(info: NsdServiceInfo): Pair<NsdServiceInfo?, Int?> = suspendCancellableCoroutine { c ->
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, code: Int) = c.resume(null to code)
                override fun onServiceResolved(info: NsdServiceInfo) = c.resume(info to null)
            },
        )
    }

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

    private companion object {
        const val RESOLVE_MS = 5_000L
        const val PAUSE_MS = 200L
    }
}
