package com.oratakashi.wwm.guard.presentation.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.LocalSetup
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The setup up to Android 10. */
class LocalSetupViewModel(
    private val repository: DeviceStateRepository,
    pairing: PairingRepository,
    private val setup: LocalSetup,
) : ViewModel() {
    private val device = MutableStateFlow(repository.read())

    val state: StateFlow<SetupState> = combine(device, pairing.lost) { d, lost -> SetupState(d, lost = lost) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SetupState(device.value))

    fun refresh() {
        device.value = repository.read()
    }

    fun finish() {
        viewModelScope.launch { if (repository.read().storage) setup.finish() }
    }
}
