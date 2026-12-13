package com.yuanbao.shortrange.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * 国产 ROM 白名单引导，微调自 zspro/stopscrolling 的 RomCompat.kt（MIT，2026-10）：
 * 保留实测组件名与逐级 fallback，替换应用名与文案，新增「后台弹出界面」入口。
 */
object RomCompat {
    data class RomLink(val title: String, val desc: String, val pkg: String? = null, val cls: String? = null, val action: String? = null)

    fun detect(): String {
        val m = Build.MANUFACTURER.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> "澎湃OS / MIUI"
            m.contains("huawei") -> "HarmonyOS / EMUI"
            m.contains("honor") -> "MagicOS"
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> "ColorOS"
            m.contains("vivo") || m.contains("iqoo") -> "OriginOS / Funtouch"
            m.contains("samsung") -> "One UI"
            else -> Build.MANUFACTURER
        }
    }

    fun jumps(): List<RomLink> {
        val m = Build.MANUFACTURER.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> listOf(
                RomLink("自启动管理", "允许本应用开机自启并在后台运行", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                RomLink("省电策略", "把省电策略改为「无限制」", "com.miui.securitycenter", "com.miui.powercenter.legacypowerrank.PowerDetailActivity"),
                RomLink("后台弹出界面", "允许后台弹出界面，遮罩才能盖住娱乐应用", "com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity"),
                batteryOptimizationLink(), appDetailsLink()
            )
            m.contains("huawei") -> listOf(
                RomLink("启动管理", "关闭自动管理，手动允许自启动、关联启动、后台活动", "com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                RomLink("手机管家主页", "在管家中手动放行", "com.huawei.systemmanager", "com.huawei.systemmanager.mainscreen.MainScreenActivity"),
                batteryOptimizationLink(), appDetailsLink()
            )
            m.contains("honor") -> listOf(
                RomLink("自启动管理", "允许后台活动", "com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                RomLink("手机管家主页", "在管家中手动放行", "com.hihonor.systemmanager", "com.hihonor.systemmanager.mainscreen.MainScreenActivity"),
                batteryOptimizationLink(), appDetailsLink()
            )
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> listOf(
                RomLink("自启动管理", "允许自启动与后台运行", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                RomLink("后台弹出界面", "允许后台弹出界面", "com.coloros.safecenter", "com.coloros.safecenter.permission.PermissionTopActivity"),
                batteryOptimizationLink(), appDetailsLink()
            )
            m.contains("vivo") || m.contains("iqoo") -> listOf(
                RomLink("自启动与后台弹出", "允许自启动、关联启动与后台弹出界面", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                batteryOptimizationLink(), appDetailsLink()
            )
            m.contains("samsung") -> listOf(batteryOptimizationLink(), appDetailsLink())
            else -> listOf(batteryOptimizationLink(), appDetailsLink())
        }
    }

    private fun batteryOptimizationLink() = RomLink(
        "电池优化白名单", "关闭电池优化，避免系统推迟同步与自检",
        action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
    )

    private fun appDetailsLink() = RomLink("应用详情页", "上面的入口打不开时，从这里手动放行", action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS)

    /** 逐级 fallback：显式组件 → 应用详情页 → 设置首页，保证点击必有响应。 */
    fun open(context: Context, link: RomLink): Boolean {
        val attempts = mutableListOf<Intent>()
        if (link.pkg != null && link.cls != null) {
            attempts += Intent().setComponent(ComponentName(link.pkg, link.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        when (link.action) {
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS -> attempts += Intent(link.action, Uri.parse("package:" + context.packageName))
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS -> attempts += Intent(link.action, Uri.parse("package:" + context.packageName))
            null -> {}
            else -> attempts += Intent(link.action)
        }
        attempts += Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        attempts += Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (i in attempts) {
            if (runCatching { context.startActivity(i); true }.getOrDefault(false)) return true
        }
        return false
    }
}
