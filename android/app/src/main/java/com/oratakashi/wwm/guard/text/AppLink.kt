package com.oratakashi.wwm.guard.text

import android.content.Context
import android.content.Intent
import android.net.Uri

/** How a notification opens a certain place in the app. */
object AppLink {
    private const val INCIDENT = "incident"
    private const val CLOSE_GAME = "close_game"

    data class Target(val incident: Long, val closeGame: Boolean)

    fun open(context: Context, incident: Long? = null, closeGame: Boolean = false): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            incident?.let { putExtra(INCIDENT, it) }
            putExtra(CLOSE_GAME, closeGame)
        }

    fun read(intent: Intent): Target? {
        val id = intent.getLongExtra(INCIDENT, 0).takeIf { it > 0 } ?: return null
        return Target(id, intent.getBooleanExtra(CLOSE_GAME, false))
    }

    val releases = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/oratakashi/where-winds-meet-indonesian-patch/releases/tag/latest"))

    /** `null` when the game is not installed (any more). */
    fun game(context: Context): Intent? = context.packageManager.getLaunchIntentForPackage("com.netease.yysls")
}
