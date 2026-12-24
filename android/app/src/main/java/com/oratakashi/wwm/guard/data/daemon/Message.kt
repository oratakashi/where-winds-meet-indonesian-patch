package com.oratakashi.wwm.guard.data.daemon

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** An answer to a request (`id`), or a pushed snapshot. */
@Serializable
internal data class Message(
    val id: Long? = null,
    val ok: JsonElement? = null,
    val error: RefusalDto? = null,
    val snapshot: JsonElement? = null,
)
