package com.oratakashi.wwm.guard.domain.repository

interface AppInfo {
    /** Version of the daemon that came with this app. */
    val daemonVersion: String

    /** The app's language: `id` or `en`. */
    val language: String
}
