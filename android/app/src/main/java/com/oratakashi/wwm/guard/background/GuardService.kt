package com.oratakashi.wwm.guard.background

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.repository.GameWatcher
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation
import com.oratakashi.wwm.guard.text.AppLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Up to Android 10: keeps the app's process, and with it the daemon, alive, and tells the daemon
 * whether the game is open.
 */
class GuardService : Service() {
    private val guard: GuardRepository by inject()
    private val game: GameWatcher by inject()
    private val verify: VerifyInstallation by inject()
    private val report: ReportStatus by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch { guard.link.collect { if (it is DaemonLink.Connected) report(it.status) } }
        scope.launch { watch() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(ID, notification())
        return START_STICKY
    }

    private suspend fun watch() {
        var told: GameState? = null
        var quiet = 0L
        var start: Job? = null
        while (true) {
            val now = game.state()
            if (now != told || quiet >= REPEAT_MS) {
                val answer = guard.tellGame(now)
                told = now.takeIf { answer is Outcome.Ok }
                quiet = 0
                if (answer == Outcome.Fail(GuardError.DaemonUnavailable) && start?.isActive != true) {
                    // Beside this loop: the first check may download, and waits to hear of the game.
                    start = scope.launch { if (verify() != VerifyInstallation.Result.Checked) delay(GIVE_UP_MS) }
                }
            }
            delay(PAUSE_MS)
            quiet += PAUSE_MS
        }
    }

    private fun notification(): Notification {
        val channel = NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_MIN)
            .setName(getString(R.string.service_channel))
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
        val open = AppLink.open(this)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(R.string.service_title))
            .setContentText(getString(R.string.service_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
    }

    override fun onDestroy() = scope.cancel()

    companion object {
        private const val CHANNEL = "service"
        private const val ID = 3
        private const val PAUSE_MS = 3_000L

        /** The daemon believes us for 30 seconds. */
        private const val REPEAT_MS = 15_000L
        private const val GIVE_UP_MS = 60_000L

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))

        fun stop(context: Context) = context.stopService(Intent(context, GuardService::class.java))
    }
}
