package com.oratakashi.wwm.guard.data.daemon

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class StartRequest(@SerialName("app_pub") val appPub: String, val lang: String)
