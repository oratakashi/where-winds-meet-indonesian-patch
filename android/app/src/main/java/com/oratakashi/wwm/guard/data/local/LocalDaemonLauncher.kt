package com.oratakashi.wwm.guard.data.local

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
import kotlinx.coroutines.withContext

/** Runs the daemon as the app itself. It ends with the app's process. */
internal class LocalDaemonLauncher(
    private val session: SessionStore,
    private val key: AppKey,
    /** The unpacked daemon in the app's native library folder. */
    private val binary: String,
    /** Private to the app. */
    private val data: String,
    private val hasStorage: () -> Boolean,
    private val language: () -> String,
) : DaemonLauncher {
    override suspend fun launch(): Outcome<Unit> {
        if (!hasStorage()) {
            // Taken back: the setup has to come again.
            session.setPaired(false)
            return Outcome.Fail(GuardError.NotPaired)
        }
        val request = wireJson.encodeToString(StartRequest(key.publicBase64, language()))
        val line = try {
            // No timeout: the daemon answers within 25 seconds, also when it has to replace another.
            withContext(Dispatchers.IO) {
                val p = ProcessBuilder(binary, "start", "--in-app", data).start()
                p.outputStream.use { it.write("$request\n".toByteArray()) }
                p.inputStream.bufferedReader().use { it.readLine() }
            }.orEmpty()
        } catch (e: IOException) {
            Log.w("PatchGuard", "start", e)
            return Outcome.Fail(GuardError.StartFailed(e.message.orEmpty()))
        }
        return session.accept(line)
    }
}
