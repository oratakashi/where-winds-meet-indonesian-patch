package com.oratakashi.wwm.guard.data.daemon

/** Signs for the app. The real one lives in the Android Keystore. */
internal interface AppKey {
    /** X.509 SubjectPublicKeyInfo, base64. */
    val publicBase64: String

    /** ECDSA over SHA-256, ASN.1 DER. */
    fun sign(message: ByteArray): ByteArray
}
