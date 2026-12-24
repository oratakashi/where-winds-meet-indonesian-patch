package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.model.DeviceReadiness

interface DeviceStateRepository {
    fun read(): DeviceReadiness
}
