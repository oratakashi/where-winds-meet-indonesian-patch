package com.oratakashi.wwm.guard.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Setup : Route

    @Serializable
    data object Home : Route

    @Serializable
    data object History : Route

    @Serializable
    data object Settings : Route

    /** @param closeGame ask right away whether the game may be closed */
    @Serializable
    data class EventDetail(val incident: Long, val closeGame: Boolean = false) : Route
}
