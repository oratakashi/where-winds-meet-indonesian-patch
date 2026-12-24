package com.oratakashi.wwm.guard.data.daemon

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Where the daemon listens, and the key it proves itself with; both learned over ADB. */
internal data class DaemonAddress(val port: Int, val publicKey: String) {
    companion object {
        fun of(reply: StartReply): DaemonAddress? {
            val port = reply.port?.takeIf { it in 1..65535 } ?: return null
            return DaemonAddress(port, reply.daemonPub ?: return null)
        }
    }
}

/** Signs for the app. The real one lives in the Android Keystore. */
internal interface AppKey {
    /** X.509 SubjectPublicKeyInfo, base64. */
    val publicBase64: String

    /** ECDSA over SHA-256, ASN.1 DER. */
    fun sign(message: ByteArray): ByteArray
}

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

internal object Handshake {
    const val NONCE_BYTES = 32

    class NotTheDaemon(cause: Throwable? = null) : IOException("this is not the daemon", cause)

    fun nonce() = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }

    /** Checks the daemon's proof first; only then returns ours. */
    fun answer(address: DaemonAddress, key: AppKey, nonceApp: ByteArray, challenge: Challenge): Proof {
        try {
            val daemonPub = Base64.getDecoder().decode(address.publicKey)
            val nonceDaemon = Base64.getDecoder().decode(challenge.nonce)
            if (nonceDaemon.size != NONCE_BYTES) throw NotTheDaemon()
            val appPub = Base64.getDecoder().decode(key.publicBase64)
            val transcript = Transcript(address.port, nonceApp, nonceDaemon, appPub, daemonPub)
            val sig = Base64.getDecoder().decode(challenge.sig)
            if (!verify(daemonPub, transcript.bytes(Transcript.Role.Daemon), sig)) throw NotTheDaemon()
            val proof = key.sign(transcript.bytes(Transcript.Role.App))
            return Proof(Base64.getEncoder().encodeToString(proof))
        } catch (e: IllegalArgumentException) {
            throw NotTheDaemon(e)
        } catch (e: GeneralSecurityException) {
            throw NotTheDaemon(e)
        }
    }

    fun verify(spki: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        val public: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
        return Signature.getInstance("SHA256withECDSA").run {
            initVerify(public)
            update(message)
            verify(signature)
        }
    }
}
