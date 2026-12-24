package com.oratakashi.wwm.guard.background

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.models.Notice
import com.oratakashi.wwm.guard.domain.models.ReportedIncident
import com.oratakashi.wwm.guard.domain.repository.GuardNotifier
import com.oratakashi.wwm.guard.text.AppLink
import com.oratakashi.wwm.guard.text.IncidentText

internal class NotificationService(private val context: Context) : GuardNotifier {
    private val manager = NotificationManagerCompat.from(context)

    override fun show(report: ReportedIncident) {
        val id = report.incident.id
        val title = IncidentText.title(context, report.notice)
        val open = activity(AppLink.open(context, id), id)
        val n = builder(if (report.notice.needsAction) ACTION else INFO, title, IncidentText.body(context, report), open)
            .setWhen(report.incident.at * 1000)
            .setShowWhen(true)
        when (report.notice) {
            Notice.Reinstalled, Notice.NoMatch -> n.addAction(0, text(R.string.incident_details), open)
            Notice.ReinstalledOpenGame -> activity(AppLink.game(context), id)?.let {
                n.addAction(0, text(R.string.open_game), it)
            }
            Notice.CloseGame, Notice.RestartGame -> {
                // The app asks first: closing the game can end a fight.
                if (report.notice == Notice.CloseGame) {
                    val close = activity(AppLink.open(context, id, closeGame = true), id, CLOSE)
                    n.addAction(0, text(R.string.close_and_install), close)
                }
                n.addAction(0, text(R.string.later), action(NotificationActionReceiver.LATER, id))
            }
            Notice.Failed -> n.addAction(0, text(R.string.retry), action(NotificationActionReceiver.RETRY, id))
            Notice.Paused -> n.addAction(0, text(R.string.resume_guard), action(NotificationActionReceiver.RESUME, id))
        }
        post(TAG_INCIDENT, id.toInt(), n)
    }

    override fun withdraw(incident: Long) = manager.cancel(TAG_INCIDENT, incident.toInt())

    override fun guardOff(network: Boolean) = post(
        TAG_OFF,
        0,
        builder(
            ACTION,
            text(R.string.link_off_title),
            text(if (network) R.string.guard_off_network else R.string.guard_off_notice),
            activity(AppLink.open(context), 0),
        ),
    )

    override fun guardOn() = manager.cancel(TAG_OFF, 0)

    private fun text(id: Int) = context.getString(id)

    private fun builder(channel: String, title: String, text: String, open: PendingIntent?) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(if (channel == ACTION) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(open)

    /** @param variant tells intents for the same incident apart, whose extras Android ignores */
    private fun activity(intent: Intent?, id: Long, variant: Int = 0): PendingIntent? = intent?.let {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        PendingIntent.getActivity(context, id.toInt() * 2 + variant, it, flags)
    }

    private fun action(name: String, id: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).setAction(name).setData(Uri.parse("incident:$id"))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    @SuppressLint("MissingPermission") // Checked right here.
    private fun post(tag: String, id: Int, n: NotificationCompat.Builder) {
        // Without the permission the home screen and the history still tell.
        if (!manager.areNotificationsEnabled()) return
        channels()
        manager.notify(tag, id, n.build())
    }

    /** Again every time: the names follow the language. */
    private fun channels() = manager.createNotificationChannelsCompat(
        listOf(
            NotificationChannelCompat.Builder(ACTION, NotificationManagerCompat.IMPORTANCE_HIGH).setName(text(R.string.channel_action)).build(),
            NotificationChannelCompat.Builder(INFO, NotificationManagerCompat.IMPORTANCE_LOW).setName(text(R.string.channel_info)).build(),
        ),
    )

    companion object {
        const val TAG_INCIDENT = "incident"
        private const val TAG_OFF = "off"
        private const val ACTION = "action"
        private const val INFO = "info"
        private const val CLOSE = 1
    }
}
