package com.oratakashi.wwm.guard.data.daemon

import java.security.MessageDigest

/** Both sides sign this, see `app/crates/guardd/src/auth.rs`. */
internal class Transcript(
    private val port: Int,
    private val nonceApp: ByteArray,
    private val nonceDaemon: ByteArray,
    private val appPub: ByteArray,
    private val daemonPub: ByteArray,
) {
    enum class Role { App, Daemon }

    fun bytes(role: Role): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256")
        return "wwm-guard-ipc-v1\u0000${role.name.lowercase()}\u0000".toByteArray() +
            byteArrayOf((port shr 8).toByte(), port.toByte()) +
            nonceApp + nonceDaemon + sha.digest(appPub) + sha.digest(daemonPub)
    }
}
