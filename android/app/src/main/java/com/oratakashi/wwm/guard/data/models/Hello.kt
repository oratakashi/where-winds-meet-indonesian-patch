package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.Serializable

@Serializable
internal data class Hello(val v: Int, val nonce: String)
