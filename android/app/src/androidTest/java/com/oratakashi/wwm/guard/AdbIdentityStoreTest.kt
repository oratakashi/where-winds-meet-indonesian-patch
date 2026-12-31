package com.oratakashi.wwm.guard

import androidx.test.platform.app.InstrumentationRegistry
import com.oratakashi.wwm.guard.data.adb.AdbIdentity
import com.oratakashi.wwm.guard.data.adb.AdbIdentityStore
import java.io.File
import java.security.KeyStore
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Against the real Android Keystore. For a throwaway emulator only: it removes the wrapping key
 * the installed app uses, and Gradle uninstalls the app afterwards.
 */
class AdbIdentityStoreTest {
    private val file = File(InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir, "adb-identity-test")
    private val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** A new instance each time, so nothing comes from memory. */
    private fun load() = AdbIdentityStore(file).load()

    @After
    fun clean() = AdbIdentityStore(file).delete()

    @Test
    fun theSameKeyIsReadBack() {
        val made = load()
        assertArrayEquals(made.encoded(), load().encoded())
        made.certificate.verify(made.certificate.publicKey)
        assertEquals((made.privateKey as RSAPrivateCrtKey).modulus, (made.certificate.publicKey as RSAPublicKey).modulus)
    }

    @Test
    fun theFileDoesNotHoldThePlainKey() {
        val start = load().encoded().copyOfRange(0, 64).toString(Charsets.ISO_8859_1)
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(start))
    }

    @Test
    fun aDamagedFileGivesANewKey() {
        var old = load().encoded()
        val damages = listOf<(ByteArray) -> ByteArray>(
            { it.apply { this[lastIndex] = (this[lastIndex] + 1).toByte() } },
            { it.copyOf(20) },
            { it.copyOf(3) },
        )
        for (damage in damages) {
            file.writeBytes(damage(file.readBytes()))
            val new = load().encoded()
            assertFalse(old.contentEquals(new))
            assertArrayEquals(new, load().encoded())
            old = new
        }
    }

    @Test
    fun aLostWrappingKeyGivesANewKey() {
        val old = load().encoded()
        keystore.deleteEntry("adb-identity")
        val new = load().encoded()
        assertFalse(old.contentEquals(new))
        assertArrayEquals(new, load().encoded())
    }

    @Test
    fun deleteForgetsTheKey() {
        val store = AdbIdentityStore(file)
        val old = store.load().encoded()
        store.delete()
        assertFalse(file.exists())
        assertFalse(keystore.containsAlias("adb-identity"))
        assertFalse(old.contentEquals(store.load().encoded()))
    }

    private fun AdbIdentity.encoded() = privateKey.encoded
}
