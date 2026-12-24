package com.oratakashi.wwm.guard.data.adb

import android.util.Log
import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

internal class AdbPairingRepository(
    private val transport: AdbTransport,
    private val session: SessionStore,
    private val identity: AdbIdentityStore,
    finder: AdbServiceFinder,
    scope: CoroutineScope,
) : PairingRepository {
    override val paired: Flow<Boolean> = session.paired
    override val lost: Flow<Boolean> = session.lost

    /** Shared: the setup screen and the notification look for the same dialog. */
    override val dialogPort: Flow<Int?> = finder.port(AdbServiceFinder.Service.Pairing)
        .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    override suspend fun pair(port: Int, code: String): Outcome<Unit> = try {
        runInterruptible(Dispatchers.IO) { transport.pair(port, code) }
        session.setPaired(true)
        Done
    } catch (e: IOException) {
        Log.w("PatchGuard", "pairing", e)
        Outcome.Fail(GuardError.PairingRejected)
    }

    override suspend fun forget() {
        withContext(Dispatchers.IO) { identity.delete() }
        session.clear()
    }
}
