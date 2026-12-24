package com.oratakashi.wwm.guard.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** After a reboot the daemon is gone; after an app update it still is the old one. */
class BootReceiver : BroadcastReceiver(), KoinComponent {
    private val prefs: PreferencesRepository by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val boot = intent.action == Intent.ACTION_BOOT_COMPLETED
        if (!boot && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // At once: a check that is overdue looks for it.
        if (boot) BootCheckService.schedule(context)
        inBackground(scope) {
            // Android removed our notifications, so this has to be told again.
            prefs.setOffReported(false)
            prefs.setRefusedNetwork(null)
            if (!boot) InstallCheckWorker.now(context)
        }
    }
}
