package com.oratakashi.wwm.guard.data.local

import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.LocalSetup
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Without ADB, "paired" means that the setup was finished. */
internal class LocalSetupRepository(
    private val session: SessionStore,
    private val prefs: PreferencesRepository,
) : PairingRepository, LocalSetup {
    override val paired: Flow<Boolean> = session.paired
    override val lost: Flow<Boolean> = session.lost
    override val dialogPort: Flow<Int?> = flowOf(null)

    override suspend fun finish() {
        // Starting the daemon needs nothing from the user.
        prefs.setAutoConnect(true)
        session.setPaired(true)
    }

    override suspend fun pair(port: Int, code: String): Outcome<Unit> = Outcome.Fail(GuardError.PairingRejected)

    override suspend fun forget() = session.clear()
}
