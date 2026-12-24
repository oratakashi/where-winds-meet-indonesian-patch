package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.Serializable

@Serializable
internal data class SnapshotTaskDto(val text: String, val percent: Int? = null)
