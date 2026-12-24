package com.oratakashi.wwm.guard.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class RootViewModel(pairing: PairingRepository) : ViewModel() {
    /** `null` until it is known. */
    val paired: StateFlow<Boolean?> = pairing.paired.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
