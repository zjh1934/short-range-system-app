package com.yuanbao.shortrange.util

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings

/** 四层权限探活，借鉴 stopscrolling/PermissionChecker.kt（MIT）。 */
object PermissionChecker {
    fun accessibilityEnabled(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        enabled?.contains(context.packageName) == true
    }.getOrDefault(false)

    fun canDrawOverlays(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun usageAccess(context: Context): Boolean = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun notifications(context: Context): Boolean = runCatching {
        val nm = context.getSystemService(android.app.NotificationManager::class.java)
        Build.VERSION.SDK_INT < 33 || (nm != null && nm.areNotificationsEnabled())
    }.getOrDefault(false)
}
