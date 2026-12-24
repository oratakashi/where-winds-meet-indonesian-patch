package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.LastSeen
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.GuardNotifier
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tells the user what is new in a status, each thing once. Must be a single instance: the
 * daemon's broadcast and the scheduled check may bring the same news at the same time.
 */
class ReportStatus(
    private val guard: GuardRepository,
    private val prefs: PreferencesRepository,
    private val notifier: GuardNotifier,
    private val app: AppInfo,
) {
    private val mutex = Mutex()

    suspend operator fun invoke(status: GuardStatus): Unit = mutex.withLock {
        status.lastCheck?.let { prefs.setLastSeen(LastSeen(it, status.allPatched)) }
        if (prefs.offReported.first()) {
            notifier.guardOn()
            prefs.setOffReported(false)
        }
        var known = prefs.incidents.first()
        // A status from before the incident proves nothing.
        val moot = known.filter { k ->
            k.incident.isOpen && k.incident.at <= (status.lastCheck ?: 0) && status.incidents.none(k.incident::isSame)
        }
        if (moot.isNotEmpty()) {
            // Before the others are shown: a new incident may have the same id.
            moot.forEach { notifier.withdraw(it.incident.id) }
            known = known - moot.toSet()
            prefs.setIncidents(known)
        }
        for (incident in status.incidents) {
            val before = known.find { it.incident.isSame(incident) }
            if (before != null && before.incident.rev >= incident.rev) continue
            val report = ReportedIncident(incident, Notice.of(incident.change, before?.incident?.change, app.daemonInApp))
            notifier.show(report)
            known = known.filterNot { it === before } + report
            // One by one: whatever stops us, nothing is told twice.
            prefs.setIncidents(known.takeLast(KEEP))
        }
        val closed = status.incidents.filterNot { it.isOpen }
        if (closed.isNotEmpty()) guard.acknowledge(closed.maxOf { it.id })
    }

    private companion object {
        const val KEEP = 20
    }
}
