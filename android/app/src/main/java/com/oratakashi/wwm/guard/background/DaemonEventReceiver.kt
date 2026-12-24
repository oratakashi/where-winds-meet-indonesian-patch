package com.oratakashi.wwm.guard.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The daemon has news. Says no more than that; the details come over the signed connection.
 * Only `shell` and the system hold the permission the manifest asks of the sender.
 */
class DaemonEventReceiver : BroadcastReceiver(), KoinComponent {
    private val guard: GuardRepository by inject()
    private val report: ReportStatus by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) = inBackground(scope) {
        (guard.status() as? Outcome.Ok)?.let { report(it.value) }
    }
}
