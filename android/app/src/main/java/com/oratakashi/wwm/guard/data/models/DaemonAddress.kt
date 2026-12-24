package com.oratakashi.wwm.guard.data.models

/** Where the daemon listens, and the key it proves itself with; both learned over ADB. */
internal data class DaemonAddress(val port: Int, val publicKey: String) {
    companion object {
        fun of(reply: StartReply): DaemonAddress? {
            val port = reply.port?.takeIf { it in 1..65535 } ?: return null
            return DaemonAddress(port, reply.daemonPub ?: return null)
        }
    }
}
