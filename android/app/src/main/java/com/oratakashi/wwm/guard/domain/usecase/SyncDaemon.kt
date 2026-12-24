package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import java.util.concurrent.atomic.AtomicBoolean

/** Brings a daemon that outlived an app update, or a change of language, up to date. */
class SyncDaemon(private val guard: GuardRepository, private val app: AppInfo) {
    /** Once per process: if the switch fails, asking again would only restart the daemon forever. */
    private val switched = AtomicBoolean()

    suspend operator fun invoke(status: GuardStatus) {
        if (status.language != app.language) guard.configure(language = app.language)
        if (status.version != app.daemonVersion && switched.compareAndSet(false, true)) guard.switchVersion()
    }
}
