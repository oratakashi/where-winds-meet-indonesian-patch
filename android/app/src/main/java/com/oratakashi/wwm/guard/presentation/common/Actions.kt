package com.oratakashi.wwm.guard.presentation.common

import com.oratakashi.wwm.guard.domain.models.GuardError
import com.oratakashi.wwm.guard.domain.models.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One thing at a time for the user, and what went wrong with the last one. */
class Actions(private val scope: CoroutineScope) {
    data class State(val busy: Boolean = false, val error: GuardError? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun <T> run(what: suspend () -> Outcome<T>, done: suspend (T) -> Unit = {}) {
        if (_state.value.busy) return
        _state.value = State(busy = true)
        scope.launch {
            when (val r = what()) {
                is Outcome.Ok -> {
                    done(r.value)
                    _state.value = State()
                }
                is Outcome.Fail -> _state.value = State(error = r.error)
            }
        }
    }
}
