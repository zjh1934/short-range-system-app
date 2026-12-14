package com.yuanbao.shortrange.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 已装应用采集（ADR-0025）：包名 + 名称 + 真实图标 + 系统应用标记 + 安装/更新时间。
 * 图标由 PackageManager.getApplicationIcon 取回并缩到 64px，UI 与回传中转仓共用。
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Bitmap? = null,
    val system: Boolean = false,
    val firstInstallTime: Long = 0L,
    val lastUpdateTime: Long = 0L
)

object InstalledApps {
    private const val ICON_PX = 64

    private fun drawableBitmap(d: Drawable?): Bitmap? {
        if (d == null) return null
        if (d is BitmapDrawable && d.bitmap != null) return scale(d.bitmap)
        return runCatching {
            val b = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); d.setBounds(0, 0, ICON_PX, ICON_PX); d.draw(c); b
        }.getOrNull()
    }

    fun scale(src: Bitmap): Bitmap = if (src.width == ICON_PX && src.height == ICON_PX) src
        else Bitmap.createScaledBitmap(src, ICON_PX, ICON_PX, true)

    /** 同步包名查询：不解码图标，供非 suspend 的兑换闸门/统一编排使用（ADR-0031）。 */
    fun launcherPackagesNow(context: Context): Set<String> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching {
            pm.queryIntentActivities(intent, 0).asSequence()
                .mapNotNull { it.activityInfo?.applicationInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())
    }

    /** 兑换页只需要包名候选，不解码图标（比 launcherApps 轻得多）。 */
    suspend fun launcherPackages(context: Context): Set<String> = withContext(Dispatchers.IO) {
        launcherPackagesNow(context)
    }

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
                val pkg = info.packageName
                val pi = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
                InstalledApp(
                    packageName = pkg,
                    label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg),
                    icon = runCatching { drawableBitmap(pm.getApplicationIcon(info)) }.getOrNull(),
                    system = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    firstInstallTime = pi?.firstInstallTime ?: 0L,
                    lastUpdateTime = pi?.lastUpdateTime ?: 0L
                )
            }
            .filter { it.label.isNotBlank() }
            .sortedWith(compareBy({ it.system }, { it.label }))
            .toList()
    }
}
