package com.oratakashi.wwm.guard.data.adb

import java.io.IOException

/** ADB to this very device. Blocking; keeps the library behind it replaceable. */
internal interface AdbTransport {
    /** @throws IOException when the code is wrong or the dialog is gone */
    fun pair(port: Int, code: String)

    /**
     * Runs [command] without a terminal, writes [input] and returns its first line of output.
     *
     * @throws NotPairedException when the device does not know our key
     * @throws IOException for everything else
     */
    fun run(port: Int, command: String, input: String): String
}

internal class NotPairedException(cause: Throwable) : IOException(cause)
