package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.Outcome

/** The switch of Wireless debugging. The app may only use it when the user allowed that. */
interface WirelessDebugging {
    /** Android can remember which networks to trust. */
    val supported: Boolean

    fun allowed(): Boolean

    /** Gives the app that right over ADB, which has to be reachable. */
    suspend fun allow(): Outcome<Unit>

    /** Takes that right away again, over ADB as well. */
    suspend fun disallow(): Outcome<Unit>

    /** Whether it worked. */
    fun set(on: Boolean): Boolean
}
