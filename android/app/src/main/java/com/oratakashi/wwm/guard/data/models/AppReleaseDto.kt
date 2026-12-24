package com.oratakashi.wwm.guard.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class AppReleaseDto(@SerialName("version_code") val versionCode: Int, val version: String)
