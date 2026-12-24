package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.data.models.Challenge
import com.oratakashi.wwm.guard.data.models.DaemonAddress
import com.oratakashi.wwm.guard.data.models.Proof
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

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
