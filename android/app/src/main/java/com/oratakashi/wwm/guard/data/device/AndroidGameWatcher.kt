package com.oratakashi.wwm.guard.data.device

import android.app.ActivityManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.repository.GameWatcher

internal class AndroidGameWatcher(private val context: Context) : GameWatcher {
    private val screen = GameScreenTime()
    private var closedAt = 0L

    /** Time of the last event read. It is read again: others may share its millisecond. */
    private var since = System.currentTimeMillis() - LOOK_BACK_MS

    @Synchronized
    override fun state(): GameState {
        val now = System.currentTimeMillis()
        if (!context.hasUsageAccess()) {
            // Nobody would notice that the game is opened again.
            return if (now - closedAt in 0 until TRUST_CLOSED_MS) GameState.Closed else GameState.Unknown
        }
        read(now)
        return screen.state(now, now - SystemClock.elapsedRealtime(), closedAt)
    }

    @Suppress("DEPRECATION") // The new names are of Android 10, the values the same.
    private fun read(now: Long) {
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(since, now) ?: return
        val e = UsageEvents.Event()
        while (events.getNextEvent(e)) {
            val isGame = e.packageName == GAME
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> screen.opened(isGame, e.timeStamp)
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if (isGame) screen.left(e.timeStamp)
            }
            since = maxOf(since, e.timeStamp)
        }
    }

    @Synchronized
    override fun close() {
        // All an app may do: a game that is downloading in a service of its own survives it.
        context.getSystemService(ActivityManager::class.java).killBackgroundProcesses(GAME)
        closedAt = System.currentTimeMillis()
    }

    private companion object {
        const val GAME = "com.netease.yysls"
        const val LOOK_BACK_MS = 24 * 3_600_000L
        const val TRUST_CLOSED_MS = 60_000L
    }
}
