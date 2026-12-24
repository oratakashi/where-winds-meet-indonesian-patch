package com.oratakashi.wwm.guard.data.daemon

import com.oratakashi.wwm.guard.domain.model.AppRelease
import com.oratakashi.wwm.guard.domain.model.GameState
import com.oratakashi.wwm.guard.domain.model.GuardStatus
import com.oratakashi.wwm.guard.domain.model.GuardTask
import com.oratakashi.wwm.guard.domain.model.GuardedFile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class SnapshotDto(
    val version: String,
    val game: String,
    val dir: String? = null,
    val files: List<FileDto>,
    val paused: Boolean,
    @SerialName("auto_update") val autoUpdate: Boolean = true,
    val lang: String = "id",
    val task: TaskDto? = null,
    val incidents: List<IncidentDto> = emptyList(),
    @SerialName("last_check") val lastCheck: Long = 0,
    @SerialName("app_release") val appRelease: AppReleaseDto? = null,
) {
    @Serializable
    data class FileDto(val name: String, val status: String, val detail: String = "")

    @Serializable
    data class TaskDto(val text: String, val percent: Int? = null)

    fun toStatus() = GuardStatus(
        version = version,
        game = when (game) {
            "closed" -> GameState.Closed
            "running" -> GameState.Running
            else -> GameState.Unknown
        },
        folder = dir,
        files = files.map { f ->
            val state = GuardedFile.State.entries.firstOrNull { it.name.equals(f.status, ignoreCase = true) }
            GuardedFile(f.name, state ?: GuardedFile.State.Unknown, f.detail)
        },
        paused = paused,
        autoUpdate = autoUpdate,
        language = lang,
        task = task?.let { GuardTask(it.text, it.percent) },
        incidents = incidents.mapNotNull { it.toIncident() },
        lastCheck = lastCheck.takeIf { it > 0 },
        appRelease = appRelease?.let { AppRelease(it.versionCode, it.version) },
    )
}
