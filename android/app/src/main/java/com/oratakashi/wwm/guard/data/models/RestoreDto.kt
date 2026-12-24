package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class RestoreDto(
    val restored: List<String>,
    val failed: List<String> = emptyList(),
    @SerialName("restart_game") val restartGame: Boolean = false,
)
