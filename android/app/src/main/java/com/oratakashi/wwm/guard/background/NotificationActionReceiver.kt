package com.oratakashi.wwm.guard.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/** Buttons that do not need the app on screen. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart?.toLongOrNull() ?: return
        NotificationManagerCompat.from(context).cancel(NotificationService.TAG_INCIDENT, id.toInt())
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
