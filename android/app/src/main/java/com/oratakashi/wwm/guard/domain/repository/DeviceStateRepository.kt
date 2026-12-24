package com.oratakashi.wwm.guard.domain.repository

import com.oratakashi.wwm.guard.domain.models.DeviceReadiness

interface DeviceStateRepository {
    fun read(): DeviceReadiness
}
