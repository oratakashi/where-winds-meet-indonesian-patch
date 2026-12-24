package com.oratakashi.wwm.guard.data.adb

import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbPairingRequiredException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

internal class LibAdbTransport(private val identity: AdbIdentityStore) : AdbTransport {
    private class Manager(private val id: AdbIdentity) : AbsAdbConnectionManager() {
        init {
            setApi(Build.VERSION.SDK_INT)
            // Never anything but this device, whatever mDNS says.
            hostAddress = "127.0.0.1"
            setTimeout(10, TimeUnit.SECONDS)
            isThrowOnUnauthorised = true
        }

        override fun getPrivateKey(): PrivateKey = id.privateKey
        override fun getCertificate(): Certificate = id.certificate
        override fun getDeviceName() = "WWM Patch Guard"
    }

    override fun pair(port: Int, code: String) {
        val manager = Manager(identity.load())
        try {
            manager.pair(port, code)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            // Only the kind of failure: the message could carry the code.
            throw IOException("pairing failed: ${e.javaClass.simpleName}")
        }
    }

    override fun run(port: Int, command: String, input: String): String {
        val manager = Manager(identity.load())
        try {
            if (!manager.connect(port)) throw IOException("ADB did not accept the connection")
            // `exec:` has no terminal that would echo the input or change line ends.
            val stream = manager.openStream("exec:$command")
            stream.openOutputStream().apply {
                write((input + "\n").toByteArray())
                flush()
            }
            return stream.openInputStream().firstLine()
        } catch (e: AdbPairingRequiredException) {
            throw NotPairedException(e)
        } catch (e: AdbAuthenticationFailedException) {
            throw NotPairedException(e)
        } finally {
            runCatching { manager.disconnect() }
        }
    }

    /**
     * Only up to the line end: libadb 3.1.1 can wait forever for the end of a stream that the
     * other side closed before everything was read.
     */
    private fun java.io.InputStream.firstLine(): String {
        val line = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (line.size() < MAX_LINE) {
            val n = read(buf)
            if (n < 0) break
            val end = (0 until n).firstOrNull { buf[it] == '\n'.code.toByte() }
            line.write(buf, 0, end ?: n)
            if (end != null) break
        }
        return line.toString("UTF-8")
    }

    private companion object {
        const val MAX_LINE = 16 * 1024
    }
}
