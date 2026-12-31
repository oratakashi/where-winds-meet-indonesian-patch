package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.repository.WirelessDebugging
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Gets the daemon going. If the user allowed it, Wireless debugging is on only for as long as
 * that takes. Must be a single instance: it owns that switch.
 */
class ConnectGuard(
    private val guard: GuardRepository,
    private val ensureRunning: EnsureDaemonRunning,
    private val device: DeviceStateRepository,
    private val debugging: WirelessDebugging,
    private val prefs: PreferencesRepository,
) {
    private val mutex = Mutex()

    /** Held only to decide about the switch and the permission, never for a whole connection. */
    private val ownership = Mutex()

    /** @param byUser someone is there to answer Android's question about the network */
    suspend operator fun invoke(byUser: Boolean = true): Outcome<Unit> = mutex.withLock {
        // The app may have died the last time before it could do this.
        cleanUp()
        if (guard.status() is Outcome.Ok) return Done
        val now = device.read()
        // Turning it off again ends the daemon, unless USB debugging keeps adbd alive.
        val mayTurnOn = now.wifi && now.usbDebugging && !now.wirelessDebugging &&
            prefs.autoConnect.first() && debugging.allowed()
        if (!mayTurnOn) return ensureRunning()
        // Turning it on would bring up the same question every time.
        if (!byUser && prefs.refusedNetwork.first() == now.wifiNetwork) return Outcome.Fail(GuardError.NetworkNotTrusted)
        try {
            if (!takeSwitch()) return ensureRunning()
            val result = startOnceAllowed(now.wifiNetwork)
            prefs.setRefusedNetwork(now.wifiNetwork.takeIf { result == Outcome.Fail(GuardError.NetworkNotTrusted) })
            result
        } finally {
            withContext(NonCancellable) { cleanUp() }
        }
    }

    /** Turns off what a dead app left on, unless a connection is being made right now. */
    suspend fun tidy() {
        if (!mutex.tryLock()) return
        try {
            cleanUp()
        } finally {
            mutex.unlock()
        }
    }

    /** Takes the permission away, unless the switch is ours: without it nothing could turn it off again. */
    suspend fun disallow(): Outcome<Unit> = ownership.withLock {
        if (prefs.debuggingIsOurs.first()) Done else debugging.disallow()
    }

    /** Asked again under the lock: the user may have taken the permission back just now. */
    private suspend fun takeSwitch(): Boolean = ownership.withLock {
        if (!prefs.autoConnect.first() || !debugging.allowed()) return@withLock false
        // Written down first: a note too many is harmless, a missing one leaves it on.
        prefs.setDebuggingIsOurs(true)
        debugging.set(true)
        true
    }

    /** On a network that is new to it, Android opens no port until the user has agreed. */
    private suspend fun startOnceAllowed(network: Long?): Outcome<Unit> {
        val off = Outcome.Fail(GuardError.WirelessDebuggingOff)
        val blind = Outcome.Fail(GuardError.DiscoveryFailed)
        var result: Outcome<Unit> = off
        return withTimeoutOrNull(ANSWER_MS) {
            result = ensureRunning()
            while (result == off || result == blind) {
                delay(PAUSE_MS)
                result = ensureRunning()
            }
            result
        } ?: when {
            // Not looking is not the same as finding no port.
            result == blind -> blind
            device.read().wifiNetwork == network -> Outcome.Fail(GuardError.NetworkNotTrusted)
            else -> off
        }
    }

    private suspend fun cleanUp() {
        if (!prefs.debuggingIsOurs.first()) return
        if (debugging.set(false)) prefs.setDebuggingIsOurs(false)
    }

    private companion object {
        const val ANSWER_MS = 90_000L
        const val PAUSE_MS = 500L
    }
}
