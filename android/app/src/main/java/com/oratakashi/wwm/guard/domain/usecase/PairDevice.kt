package com.oratakashi.wwm.guard.domain.usecase

import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import com.oratakashi.wwm.guard.domain.models.then
import com.oratakashi.wwm.guard.domain.repository.PairingRepository

/** Pairs with the code from the system dialog, then starts the daemon. */
class PairDevice(private val pairing: PairingRepository, private val ensureRunning: EnsureDaemonRunning) {
    suspend operator fun invoke(port: Int, typed: String): Outcome<Unit> {
        // Keyboards add spaces, and some people type the gap they see.
        val code = typed.filterNot { it.isWhitespace() || it == '-' }
        if (code.length != CODE_LENGTH || !code.all { it in '0'..'9' }) {
            return Outcome.Fail(GuardError.PairingRejected)
        }
        return pairing.pair(port, code).then { ensureRunning() }
    }

    private companion object {
        const val CODE_LENGTH = 6
    }
}
