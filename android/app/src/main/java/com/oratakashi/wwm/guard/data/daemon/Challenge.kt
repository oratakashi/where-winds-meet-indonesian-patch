package com.oratakashi.wwm.guard.data.daemon

import kotlinx.serialization.Serializable

@Serializable
internal data class Challenge(val v: Int, val nonce: String, val sig: String)
