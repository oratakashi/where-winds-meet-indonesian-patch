package com.oratakashi.wwm.guard.data.daemon

import kotlinx.serialization.Serializable

@Serializable
internal data class RefusalDto(val code: String, val message: String)
