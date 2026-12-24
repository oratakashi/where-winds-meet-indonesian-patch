package com.oratakashi.wwm.guard.domain.models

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
