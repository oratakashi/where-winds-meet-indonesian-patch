package com.oratakashi.wwm.guard

import com.oratakashi.wwm.guard.data.daemon.KeystoreAppKey
import java.security.KeyFactory
import java.security.KeyStore
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeystoreAppKeyTest {
    @Test
    fun itsSignaturesVerifyWithThePublicHalf() {
        val key = KeystoreAppKey()
        val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(key.publicBase64)))
        val message = "hello".toByteArray()
        val signature = key.sign(message)
        assertTrue(
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(public)
                update(message)
                verify(signature)
            },
        )
    }

    @Test
    fun theKeyStaysAndCannotBeExported() {
        assertEquals(KeystoreAppKey().publicBase64, KeystoreAppKey().publicBase64)
        val private = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey("daemon-ipc", null)
        assertNull(private.encoded)
    }
}
