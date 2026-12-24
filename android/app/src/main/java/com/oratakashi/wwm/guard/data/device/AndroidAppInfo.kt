package com.oratakashi.wwm.guard.data.device

import android.content.Context
import android.os.Build
import com.oratakashi.wwm.guard.BuildConfig
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.domain.repository.AppInfo

internal class AndroidAppInfo(private val context: Context) : AppInfo {
    override val versionCode = BuildConfig.VERSION_CODE
    override val daemonVersion = BuildConfig.DAEMON_VERSION
    override val daemonInApp = DAEMON_IN_APP

    /** Asked every time: the user can change it while the app runs. */
    override val language get() = context.getString(R.string.language_code)

    companion object {
        val DAEMON_IN_APP = Build.VERSION.SDK_INT <= 29
    }
}
