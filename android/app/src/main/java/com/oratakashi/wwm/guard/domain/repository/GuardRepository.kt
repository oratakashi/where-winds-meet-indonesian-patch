package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.DaemonLink
import com.oratakashi.wwm.guard.domain.models.GameState
import com.oratakashi.wwm.guard.domain.models.GuardStatus
import com.oratakashi.wwm.guard.domain.models.HistoryLine
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.RestoreResult
import kotlinx.coroutines.flow.Flow

interface GuardRepository {
    /** Stays connected to the daemon while collected. */
    val link: Flow<DaemonLink>

    suspend fun status(): Outcome<GuardStatus>

    /** One ordinary pass over the files. */
    suspend fun verify(): Outcome<GuardStatus>

    /** Also looks for a new release, whatever is cached. */
    suspend fun checkNow(): Outcome<Unit>

    /** For a daemon that runs in the app; it forgets this after 30 seconds. */
    suspend fun tellGame(state: GameState): Outcome<Unit>

    /** Only ever after the user confirmed it. */
    suspend fun closeGameAndInstall(): Outcome<Unit>

    /** Over files of an unknown version. [folder] is the one the user saw when confirming. */
    suspend fun forceInstall(folder: String): Outcome<Unit>

    /** Pauses the guard and puts the game's own files back. */
    suspend fun restore(): Outcome<RestoreResult>

    /** What is `null` stays as it is. */
    suspend fun configure(paused: Boolean? = null, autoUpdate: Boolean? = null, language: String? = null): Outcome<Unit>

    suspend fun acknowledge(upTo: Long): Outcome<Unit>

    suspend fun history(): Outcome<List<HistoryLine>>

    /** Open incidents stay. */
    suspend fun clearHistory(): Outcome<Unit>

    suspend fun log(): Outcome<String>

    /** Continue as the daemon of the installed app version. */
    suspend fun switchVersion(): Outcome<Unit>

    suspend fun stop(): Outcome<Unit>
}
