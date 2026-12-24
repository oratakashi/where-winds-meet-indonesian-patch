package com.oratakashi.wwm.guard.presentation.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.models.DeviceReadiness
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn

data class SetupState(
    val device: DeviceReadiness,
    /** It worked before, until the device refused our key or the permission was taken back. */
    val lost: Boolean,
)

class SetupViewModel(private val repository: DeviceStateRepository, pairing: PairingRepository) : ViewModel() {
    private val device = MutableStateFlow(repository.read())

    /** Nothing old when the setup comes back: where it starts depends on it. */
    val state: SharedFlow<SetupState> = combine(device, pairing.lost, ::SetupState)
        .onStart { refresh() }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    fun refresh() {
        device.value = repository.read()
    }
}
