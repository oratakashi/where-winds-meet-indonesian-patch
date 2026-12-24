package com.oratakashi.wwm.guard.presentation.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.LocalSetup
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/** The setup up to Android 10. */
class LocalSetupViewModel(
    private val repository: DeviceStateRepository,
    pairing: PairingRepository,
    private val setup: LocalSetup,
) : ViewModel() {
    private val device = MutableStateFlow(repository.read())

    /** Nothing old when the setup comes back: where it starts depends on it. */
    val state: SharedFlow<SetupState> = combine(device, pairing.lost, ::SetupState)
        .onStart { refresh() }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    fun refresh() {
        device.value = repository.read()
    }

    fun finish() {
        viewModelScope.launch { if (repository.read().storage) setup.finish() }
    }
}
