package com.oratakashi.wwm.guard.data.daemon

import kotlinx.serialization.Serializable

@Serializable
internal data class HistoryDto(val at: Long, val text: String)
