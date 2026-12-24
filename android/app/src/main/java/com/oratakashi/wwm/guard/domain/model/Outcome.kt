package com.oratakashi.wwm.guard.domain.model

/** The result of something that can go wrong in ways the user has to hear about. */
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Fail(val error: GuardError) : Outcome<Nothing>
}

val Done: Outcome<Unit> = Outcome.Ok(Unit)

inline fun <T, R> Outcome<T>.then(next: (T) -> Outcome<R>): Outcome<R> = when (this) {
    is Outcome.Ok -> next(value)
    is Outcome.Fail -> this
}

sealed interface GuardError {
    /** The app has no ADB key the device accepts. */
    data object NotPaired : GuardError

    /** The code was wrong, or the pairing dialog was closed. */
    data object PairingRejected : GuardError

    /** The device's own ADB service was not found. */
    data object WirelessDebuggingOff : GuardError

    /** Android asks whether to trust this Wi-Fi network, and nobody has said yes. */
    data object NetworkNotTrusted : GuardError
    data object AdbUnreachable : GuardError

    /** ADB worked, the daemon did not start. */
    data class StartFailed(val detail: String) : GuardError
    data object DaemonUnavailable : GuardError

    /** The daemon said no; [message] is meant for the user. */
    data class Refused(val code: String, val message: String) : GuardError
}
