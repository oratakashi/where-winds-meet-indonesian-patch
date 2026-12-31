package com.oratakashi.wwm.guard.data.device

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.oratakashi.wwm.guard.data.adb.AdbTransport
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.WirelessDebugging
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

internal class AndroidWirelessDebugging(
    private val context: Context,
    private val transport: AdbTransport,
    private val connectPort: Flow<Int?>,
) : WirelessDebugging {
    override val supported = Build.VERSION.SDK_INT >= 33

    override fun allowed() = supported &&
        context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    override suspend fun allow() = change("grant", wanted = true)

    override suspend fun disallow() = change("revoke", wanted = false)

    /** `pm grant` or `pm revoke` of the permission, over ADB. */
    private suspend fun change(verb: String, wanted: Boolean): Outcome<Unit> {
        if (allowed() == wanted) return Done
        val port = withTimeoutOrNull(FIND_MS) { connectPort.filterNotNull().firstOrNull() }
            ?: return Outcome.Fail(GuardError.WirelessDebuggingOff)
        // Always prints a line: the transport waits for one.
        val command = "pm $verb --user 0 ${context.packageName} $WRITE_SECURE_SETTINGS 2>&1; echo"
        val said = try {
            withTimeoutOrNull(FIND_MS) { runInterruptible(Dispatchers.IO) { transport.run(port, command, "") } }
        } catch (e: IOException) {
            Log.w("PatchGuard", verb, e)
            null
        } ?: return Outcome.Fail(GuardError.AdbUnreachable)
        return if (allowed() == wanted) Done else Outcome.Fail(GuardError.StartFailed(said.take(200)))
    }

    override fun set(on: Boolean): Boolean = try {
        Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", if (on) 1 else 0)
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val FIND_MS = 10_000L
    }
}
