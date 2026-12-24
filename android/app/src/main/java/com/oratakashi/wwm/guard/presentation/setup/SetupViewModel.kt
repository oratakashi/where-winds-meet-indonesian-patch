package com.oratakashi.wwm.guard.presentation.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SetupState(
    val device: DeviceReadiness = DeviceReadiness(),
    /** Where the guide should be. */
    val step: GuideStep = GuideStep.Developer,
    /** It worked before, until the device refused our key. */
    val lost: Boolean = false,
)

class SetupViewModel(private val repository: DeviceStateRepository, pairing: PairingRepository) : ViewModel() {
    private val device = MutableStateFlow(repository.read())

    val state: StateFlow<SetupState> = combine(device, pairing.dialogPort, pairing.lost) { d, port, lost ->
        SetupState(d, GuideStep.of(d, dialogOpen = port != null), lost)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SetupState(device.value))

    fun refresh() {
        device.value = repository.read()
    }
}
