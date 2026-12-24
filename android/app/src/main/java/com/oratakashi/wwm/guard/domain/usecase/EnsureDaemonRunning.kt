package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.Done
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.DaemonLauncher
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Must be a single instance: two callers at a time start one daemon, not two. */
class EnsureDaemonRunning(private val guard: GuardRepository, private val launcher: DaemonLauncher) {
    private val mutex = Mutex()

    suspend operator fun invoke(): Outcome<Unit> = mutex.withLock {
        if (guard.status() is Outcome.Ok) Done else launcher.launch()
    }
}
