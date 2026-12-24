package com.oratakashi.wwm.guard.domain.repository

interface AppInfo {
    val versionCode: Int

    /** Version of the daemon that came with this app. */
    val daemonVersion: String

    /** Up to Android 10 the app runs the daemon itself, without ADB. */
    val daemonInApp: Boolean

    /** The app's language: `id` or `en`. */
    val language: String
}
