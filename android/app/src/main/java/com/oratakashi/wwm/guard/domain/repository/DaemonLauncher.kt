package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.Outcome

interface DaemonLauncher {
    /** Starts the daemon over ADB, replacing one that is running. */
    suspend fun launch(): Outcome<Unit>
}
