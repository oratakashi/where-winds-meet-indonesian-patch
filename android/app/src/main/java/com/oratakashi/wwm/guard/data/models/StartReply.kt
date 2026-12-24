package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class StartReply(
    val proto: Int? = null,
    val port: Int? = null,
    @SerialName("daemon_pub") val daemonPub: String? = null,
    val error: String? = null,
)
