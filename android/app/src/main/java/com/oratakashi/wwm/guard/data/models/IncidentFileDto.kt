package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.Serializable

@Serializable
internal data class IncidentFileDto(val state: String, val detail: String = "")
