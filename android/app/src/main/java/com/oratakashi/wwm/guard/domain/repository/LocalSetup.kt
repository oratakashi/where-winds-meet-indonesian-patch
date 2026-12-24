package com.oratakashi.wwm.guard.domain.repository

/** The setup up to Android 10: permissions instead of a pairing. */
interface LocalSetup {
    /** From now on [PairingRepository.paired] is true. */
    suspend fun finish()
}
