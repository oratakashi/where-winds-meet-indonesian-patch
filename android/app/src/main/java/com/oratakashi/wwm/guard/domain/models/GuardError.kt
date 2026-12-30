package com.oratakashi.wwm.guard.domain.models

sealed interface GuardError {
    /** The app has no ADB key the device accepts. */
    data object NotPaired : GuardError

    /** The code was wrong, or the pairing dialog was closed. */
    data object PairingRejected : GuardError

    /** The device's own ADB service was not found. */
    data object WirelessDebuggingOff : GuardError

    /** Android could not even start looking for that service: says nothing about the network. */
    data object DiscoveryFailed : GuardError

    /** Android asks whether to trust this Wi-Fi network, and nobody has said yes. */
    data object NetworkNotTrusted : GuardError
    data object AdbUnreachable : GuardError

    /** ADB worked, the daemon did not start. */
    data class StartFailed(val detail: String) : GuardError
    data object DaemonUnavailable : GuardError

    /** The daemon said no; [message] is meant for the user. */
    data class Refused(val code: String, val message: String) : GuardError
}
