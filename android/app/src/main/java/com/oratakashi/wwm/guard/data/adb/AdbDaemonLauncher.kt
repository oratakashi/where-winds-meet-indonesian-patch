package com.oratakashi.wwm.guard.data.adb

import android.util.Log
import com.oratakashi.wwm.guard.data.daemon.AppKey
import com.oratakashi.wwm.guard.data.daemon.accept
import com.oratakashi.wwm.guard.data.daemon.wireJson
import com.oratakashi.wwm.guard.data.models.StartRequest
import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.DaemonLauncher
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

internal class AdbDaemonLauncher(
    private val transport: AdbTransport,
    private val connectPort: Flow<Int?>,
    private val session: SessionStore,
    private val key: AppKey,
    /** The unpacked daemon in the app's native library folder. */
    private val binary: String,
    private val language: () -> String,
    private val findMs: Long = 10_000,
) : DaemonLauncher {
    override suspend fun launch(): Outcome<Unit> {
        if (!session.paired.first()) return Outcome.Fail(GuardError.NotPaired)
        // The flow ends without a port only when discovery could not start.
        val port = withTimeoutOrNull(findMs) { connectPort.filterNotNull().firstOrNull() ?: NO_DISCOVERY }
            ?: return Outcome.Fail(GuardError.WirelessDebuggingOff)
        if (port == NO_DISCOVERY) return Outcome.Fail(GuardError.DiscoveryFailed)
        val request = wireJson.encodeToString(StartRequest(key.publicBase64, language()))
        val line = try {
            withTimeoutOrNull(START_MS) {
                runInterruptible(Dispatchers.IO) { transport.run(port, "'$binary' start", request) }
            } ?: return Outcome.Fail(GuardError.AdbUnreachable)
        } catch (e: NotPairedException) {
            Log.w(TAG, "the device no longer knows our key", e)
            session.setPaired(false)
            return Outcome.Fail(GuardError.NotPaired)
        } catch (e: IOException) {
            Log.w(TAG, "adb", e)
            return Outcome.Fail(GuardError.AdbUnreachable)
        }
        return session.accept(line)
    }

    private companion object {
        const val TAG = "PatchGuard"
        const val NO_DISCOVERY = -1

        /** A daemon that is being replaced gets 25 seconds to finish its file. */
        const val START_MS = 40_000L
    }
}
