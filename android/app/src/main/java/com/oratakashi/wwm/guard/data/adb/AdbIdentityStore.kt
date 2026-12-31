package com.oratakashi.wwm.guard.data.adb

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.ProviderException
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.RSAPrivateCrtKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo
import org.bouncycastle.asn1.pkcs.RSAPrivateKey
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator

/**
 * The key this app is paired with. Whoever has it is `shell` on this device, so on disk it is
 * encrypted with a key that never leaves the Android Keystore. (The key itself cannot live in
 * there: TLS with it runs inside the app's own Conscrypt.)
 */
internal class AdbIdentityStore(file: File) {
    private val file = AtomicFile(file)
    private var cached: AdbIdentity? = null

    /** @throws IOException also when the Keystore does not work */
    @Synchronized
    fun load(): AdbIdentity = cached ?: try {
        (read() ?: create()).also { cached = it }
    } catch (e: GeneralSecurityException) {
        throw IOException("Keystore", e)
    } catch (e: ProviderException) {
        throw IOException("Keystore", e)
    }

    @Synchronized
    fun delete() {
        file.delete()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(WRAPPING_KEY)
        cached = null
    }

    private fun read(): AdbIdentity? = try {
        val blob = file.readFully()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey() ?: return null, GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        val pkcs8 = cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
        identityOf(privateKey(pkcs8))
    } catch (_: IOException) {
        null
    } catch (_: GeneralSecurityException) {
        null // Unreadable for good (Keystore reset): a new key means pairing again.
    } catch (_: IllegalArgumentException) {
        null // Cut short.
    }

    /**
     * Not `generatePrivate(PKCS8EncodedKeySpec)`: at least up to Android 12 that answers with a key
     * that is no [RSAPrivateCrtKey].
     */
    private fun privateKey(pkcs8: ByteArray): RSAPrivateCrtKey {
        val key = RSAPrivateKey.getInstance(PrivateKeyInfo.getInstance(pkcs8).parsePrivateKey())
        val spec = RSAPrivateCrtKeySpec(
            key.modulus, key.publicExponent, key.privateExponent,
            key.prime1, key.prime2, key.exponent1, key.exponent2, key.coefficient,
        )
        return KeyFactory.getInstance("RSA").generatePrivate(spec) as RSAPrivateCrtKey
    }

    private fun create(): AdbIdentity {
        val pair: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, newWrappingKey())
        val sealed = cipher.iv + cipher.doFinal(pair.private.encoded)
        val out = file.startWrite()
        try {
            out.write(sealed)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        return identityOf(pair.private as RSAPrivateCrtKey)
    }

    private fun wrappingKey(): SecretKey? =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(WRAPPING_KEY, null) as? SecretKey

    /** Replaces the old one, which may be the reason why nothing could be read. */
    private fun newWrappingKey(): SecretKey {
        val spec = KeyGenParameterSpec
            .Builder(WRAPPING_KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    companion object {
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val WRAPPING_KEY = "adb-identity"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128

        /** ADB only looks at the public key in the certificate, so it is made anew each time. */
        fun identityOf(key: RSAPrivateCrtKey): AdbIdentity {
            val public = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(key.modulus, key.publicExponent))
            val algorithm = AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE)
            val name = X500Name("CN=WWM Patch Guard")
            val tbs = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger.ONE))
                setSignature(algorithm)
                setIssuer(name)
                setSubject(name)
                setStartDate(Time(Date(0)))
                setEndDate(Time(Date(FAR_FUTURE)))
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(public.encoded))
            }.generateTBSCertificate()
            val signature = Signature.getInstance("SHA256withRSA").apply {
                initSign(key)
                update(tbs.getEncoded("DER"))
            }.sign()
            val der = DERSequence(
                ASN1EncodableVector().apply {
                    add(tbs)
                    add(algorithm)
                    add(DERBitString(signature))
                },
            ).encoded
            val certificate = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der))
            return AdbIdentity(key, certificate as X509Certificate)
        }

        /** 2049-12-31, the last year a certificate can write with two digits. */
        private const val FAR_FUTURE = 2_524_521_600_000L
    }
}
