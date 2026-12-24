package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.Serializable

@Serializable
internal data class SnapshotFileDto(val name: String, val status: String, val detail: String = "")
