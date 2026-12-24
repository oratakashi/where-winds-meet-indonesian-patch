package com.oratakashi.wwm.guard.background

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.usecase.PairDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Waits for the system's pairing dialog and takes its code as a reply to a notification: the
 * dialog closes as soon as the user switches to the app.
 */
class PairingService : Service() {
    private val pairing: PairingRepository by inject()
    private val pairDevice: PairDevice by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var search: Job? = null
    private var work: Job? = null
    private var port: Int? = null

    /** The last code did not work. The system closes its dialog then, so this has to be kept. */
    private var rejected = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        channel()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        ServiceCompat.startForeground(this, ID, current(), type)
        if (intent?.action == ACTION_CODE) onCode(intent) else if (search == null) search()
        return START_NOT_STICKY
    }

    private fun search() {
        search = scope.launch {
            launch {
                delay(GIVE_UP_MS)
                if (work?.isActive != true) finish()
            }
            pairing.dialogPort.collect {
                port = it
                if (work?.isActive != true) show(current())
            }
        }
    }

    private fun onCode(intent: Intent) {
        val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString().orEmpty()
        val port = port
        if (work?.isActive == true) return
        if (port == null) return show(current())
        work = scope.launch {
            show(build(R.string.pairing_working_title, R.string.pairing_working_text) { setProgress(0, 0, true) })
            when (val r = pairDevice(port, code)) {
                is Outcome.Ok -> finish(build(R.string.pairing_done_title, R.string.pairing_done_text) { ending() })
                is Outcome.Fail -> if (r.error == GuardError.PairingRejected) {
                    rejected = true
                    show(current())
                } else {
                    // Paired, but the daemon did not start: the app shows why and can retry.
                    finish(build(R.string.pairing_start_failed_title, R.string.pairing_start_failed_text) { ending() })
                }
            }
        }
    }

    private fun current(): Notification {
        val title = if (rejected) R.string.pairing_rejected_title else null
        return if (port == null) {
            val text = if (rejected) R.string.pairing_rejected_text else R.string.pairing_search_text
            build(title ?: R.string.pairing_search_title, text) {
                addAction(0, getString(R.string.cancel), service(ACTION_STOP))
            }
        } else {
            codeNotification(title ?: R.string.pairing_found_title, R.string.pairing_found_text)
        }
    }

    private fun codeNotification(title: Int, text: Int) = build(title, text) {
        val input = RemoteInput.Builder(KEY_CODE).setLabel(getString(R.string.pairing_code_label)).build()
        val reply = NotificationCompat.Action.Builder(0, getString(R.string.pairing_enter_code), service(ACTION_CODE))
            .addRemoteInput(input)
            .build()
        addAction(reply)
        addAction(0, getString(R.string.cancel), service(ACTION_STOP))
    }

    private fun build(title: Int, text: Int, more: NotificationCompat.Builder.() -> Unit): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(title))
            .setContentText(getString(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(text)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(openApp())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply(more)
            .build()

    private fun NotificationCompat.Builder.ending() {
        setOngoing(false)
        setAutoCancel(true)
    }

    private fun openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }

    @SuppressLint("NewApi") // Pairing exists from Android 11 on.
    private fun service(action: String): PendingIntent {
        val intent = Intent(this, PairingService::class.java).setAction(action)
        // The system fills in the typed code, which needs a mutable intent; it names our class.
        val mutable = action == ACTION_CODE
        return PendingIntentCompat.getForegroundService(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT, mutable)
    }

    private fun channel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(getString(R.string.pairing_channel))
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
    }

    private fun manager() = getSystemService(NotificationManager::class.java)

    private fun show(n: Notification) = manager().notify(ID, n)

    /** @param last stays behind when the service is gone */
    private fun finish(last: Notification? = null) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        last?.let { manager().notify(ID_RESULT, it) }
        stopSelf()
    }

    override fun onDestroy() = scope.cancel()

    companion object {
        private const val CHANNEL = "pairing"
        private const val ID = 1
        private const val ID_RESULT = 2
        private const val KEY_CODE = "code"
        private const val ACTION_CODE = "code"
        private const val ACTION_STOP = "stop"
        private const val GIVE_UP_MS = 10 * 60_000L

        /** Only while the app is visible: Android refuses it in the background. */
        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, PairingService::class.java))
    }
}
