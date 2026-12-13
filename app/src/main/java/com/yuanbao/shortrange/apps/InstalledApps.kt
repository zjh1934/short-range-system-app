package com.yuanbao.shortrange.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 借鉴 zspro/stopscrolling 的 AppInfoHelper.kt（MIT，2026-10）：launcher intent 查已装 APP。 */
data class InstalledApp(val packageName: String, val label: String, val launchCount: Long = 0L)

object InstalledApps {
    suspend fun launcherApps(context: Context): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val self = context.packageName
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .asSequence()
            .mapNotNull { it.activityInfo?.applicationInfo }
            .filter { it.packageName != self }
            .distinctBy { it.packageName }
            .map { info ->
                InstalledApp(
                    packageName = info.packageName,
                    label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
                )
            }
            .filter { it.label.isNotBlank() }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun appLabel(context: Context, packageName: String): String = runCatching {
        context.packageManager.getApplicationLabel(
            context.packageManager.getApplicationInfo(packageName, 0)
        ).toString()
    }.getOrDefault(packageName)
}
