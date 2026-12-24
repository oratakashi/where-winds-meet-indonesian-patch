package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.Outcome
import kotlinx.coroutines.flow.Flow

interface PairingRepository {
    val paired: Flow<Boolean>

    /** The device stopped accepting a pairing that used to work. */
    val lost: Flow<Boolean>

    /** Port of the system's open pairing dialog, `null` while there is none. */
    val dialogPort: Flow<Int?>

    suspend fun pair(port: Int, code: String): Outcome<Unit>

    /** Deletes the ADB key. The app has to be restarted before it can pair again. */
    suspend fun forget()
}
