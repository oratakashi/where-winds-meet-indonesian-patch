package com.oratakashi.wwm.guard.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.oratakashi.wwm.guard.domain.model.Outcome
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Longer than this and Android may call the app unresponsive. */
private const val PATIENCE_MS = 9_000L

private fun BroadcastReceiver.inBackground(scope: CoroutineScope, work: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            withTimeoutOrNull(PATIENCE_MS) { work() }
        } finally {
            pending.finish()
        }
    }
}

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

/** After a reboot the daemon is gone; after an app update it still is the old one. */
class BootReceiver : BroadcastReceiver(), KoinComponent {
    private val prefs: PreferencesRepository by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED
        if (!boot && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        inBackground(scope) {
            // Android removed our notifications, so this has to be told again.
            prefs.setOffReported(false)
            prefs.setNetworkRefused(false)
            if (boot) BootCheckService.schedule(context) else InstallCheckWorker.now(context)
        }
    }
}

/** Buttons that do not need the app on screen. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.toLongOrNull() ?: return
        NotificationManagerCompat.from(context).cancel(AndroidGuardNotifier.TAG_INCIDENT, id.toInt())
        when (intent.action) {
            RETRY -> InstallCheckWorker.now(context, InstallCheckWorker.CHECK)
            RESUME -> InstallCheckWorker.now(context, InstallCheckWorker.RESUME)
        }
    }

    companion object {
        const val LATER = "later"
        const val RETRY = "retry"
        const val RESUME = "resume"
    }
}
