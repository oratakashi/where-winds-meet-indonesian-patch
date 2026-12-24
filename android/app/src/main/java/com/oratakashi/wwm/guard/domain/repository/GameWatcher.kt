package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.GameState

/** Whether the game is open, for a daemon that cannot find out itself (up to Android 10). */
interface GameWatcher {
    /** Also `Running` shortly after the game left the screen. */
    fun state(): GameState

    /** Only ever after the user confirmed it. */
    fun close()
}
