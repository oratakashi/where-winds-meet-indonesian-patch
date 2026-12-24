package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class Request(
    val id: Long,
    val cmd: String,
    @SerialName("up_to") val upTo: Long? = null,
    val paused: Boolean? = null,
    @SerialName("auto_update") val autoUpdate: Boolean? = null,
    val lang: String? = null,
    val dir: String? = null,
    val state: String? = null,
)
