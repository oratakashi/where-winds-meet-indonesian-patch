package com.oratakashi.wwm.guard.data.device

import com.oratakashi.wwm.guard.domain.models.GameState

/**
 * Judges from what was on screen whether the game is open. Times are wall clock milliseconds.
 *
 * @param since when watching began
 */
internal class GameScreenTime(private val since: Long) {
    /** Any app came or went. Until then, one may have been on screen since before [since]. */
    private var changed = false
    private var openedAt: Long? = null
    private var leftAt: Long? = null

    fun opened(isGame: Boolean, at: Long) {
        changed = true
        when {
            isGame -> openedAt = at
            // The game may have crashed without a word.
            openedAt != null -> left(at)
        }
    }

    fun left(at: Long) {
        changed = true
        openedAt = null
        leftAt = at
    }

    /** @param closedAt when the user had the game closed */
    fun state(now: Long, bootedAt: Long, closedAt: Long): GameState {
        val opened = openedAt
        val left = leftAt
        return when {
            opened != null -> if (opened >= bootedAt) GameState.Running else GameState.Closed
            left != null && left > maxOf(closedAt, bootedAt) && now - left in 0 until LINGER_MS -> GameState.Running
            changed || bootedAt >= since -> GameState.Closed
            else -> GameState.Unknown
        }
    }

    private companion object {
        /** The user may come right back, for example from a chat. */
        const val LINGER_MS = 2 * 60_000L
    }
}
