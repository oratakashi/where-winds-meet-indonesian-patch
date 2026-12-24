package com.oratakashi.wwm.guard.data.device

import android.Manifest.permission.PACKAGE_USAGE_STATS
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process

@Suppress("DEPRECATION") // Its successor needs Android 10.
internal fun Context.hasUsageAccess(): Boolean =
    when (getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)) {
        AppOpsManager.MODE_ALLOWED -> true
        AppOpsManager.MODE_DEFAULT -> checkSelfPermission(PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        else -> false
    }
