package com.oratakashi.wwm.guard.data.local

import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.GameWatcher
import com.oratakashi.wwm.guard.domain.repository.GuardRepository

/** A daemon that runs as the app cannot close the game, so the app does. */
internal class LocalGuardRepository(
    private val daemon: GuardRepository,
    private val game: GameWatcher,
) : GuardRepository by daemon {
    override suspend fun closeGameAndInstall() = run {
        game.close()
        daemon.tellGame(GameState.Closed).then { daemon.closeGameAndInstall() }
    }
}
