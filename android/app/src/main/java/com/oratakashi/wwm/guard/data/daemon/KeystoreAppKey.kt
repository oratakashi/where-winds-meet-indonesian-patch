package com.oratakashi.wwm.guard.data.daemon

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** Made once per installation; the private half cannot be exported. */
internal class KeystoreAppKey : AppKey {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @get:Synchronized
    override val publicBase64: String by lazy {
        if (!store.containsAlias(ALIAS)) create()
        Base64.getEncoder().encodeToString(store.getCertificate(ALIAS).publicKey.encoded)
    }

    override fun sign(message: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(store.getKey(ALIAS, null) as PrivateKey)
        update(message)
        sign()
    }

    private fun create() {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    private companion object {
        const val ALIAS = "daemon-ipc"
    }
}
