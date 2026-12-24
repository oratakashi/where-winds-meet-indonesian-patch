package com.oratakashi.wwm.guard.data.local

import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.GameWatcher
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** A daemon that runs as the app cannot close the game, so the app does. */
internal class LocalGuardRepository(
    private val daemon: GuardRepository,
    private val game: GameWatcher,
) : GuardRepository by daemon {
    override suspend fun closeGameAndInstall() = whileClosed { daemon.closeGameAndInstall() }

    /** Without usage access nobody else could say that the game is closed; the user was told. */
    override suspend fun restore() =
        if (game.state() == GameState.Unknown) whileClosed { daemon.restore() } else daemon.restore()

    private suspend fun <T> whileClosed(work: suspend () -> Outcome<T>): Outcome<T> {
        game.close()
        return try {
            // Not simply "closed": it can still be on screen next to this app.
            daemon.tellGame(game.state()).then { work() }
        } finally {
            game.closeDone()
            // The daemon would believe the last word for another 30 seconds.
            withContext(NonCancellable) { daemon.tellGame(game.state()) }
        }
    }
}
