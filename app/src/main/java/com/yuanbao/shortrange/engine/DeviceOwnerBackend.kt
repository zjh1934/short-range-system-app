package com.yuanbao.shortrange.engine

import android.content.Context

/**
 * L2 Dhizuku / Device Owner 软接入：能力与激活状态探测 + 授权入口。
 * 参考 iamr0s/Dhizuku 2.13.1（2026-11）与《Dhizuku 架构原理、激活流程与 API 接入实践》：
 * Dhizuku.init() → isPermissionGranted() → requestPermission(listener) →
 * binderWrapper(DevicePolicyManager) 才能调 setApplicationHidden 等 DO 专属 API。
 *
 * 诚实边界：Binder 代理的实际调用（隐藏/冻结/防卸载/强制自动时间）留阶段 2.5；
 * 本文件不假装已经能冻结应用。零账号激活门槛与逃生方式见 docs/permissions.md。
 */
object DeviceOwnerBackend {
    private const val DHIZUKU_CLASS = "com.rosan.dhizuku.api.Dhizuku"
    private const val DHIZUKU_PKG = "com.rosan.dhizuku"

    enum class State { NOT_INSTALLED, NOT_ACTIVATED, PERMISSION_REQUIRED, READY }

    val policies = listOf(
        "setApplicationHidden · 隐藏受管应用",
        "setPackagesSuspended · 冻结受管应用",
        "setUninstallBlocked · 防卸载本应用",
        "setUserControlDisabledPackages · 防强停/改权限",
        "setAutoTimeEnabled · 强制自动时间，防改表",
        "setLockTaskPackages · 锁定任务模式（谨慎）"
    )

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(DHIZUKU_PKG, 0); true
    }.getOrDefault(false)

    private fun clazz() = runCatching { Class.forName(DHIZUKU_CLASS) }.getOrNull()

    fun permissionGranted(): Boolean = runCatching {
        val c = clazz() ?: return false
        c.getMethod("init", Context::class.java).invoke(null, contextOrNull ?: return false)
        c.getMethod("isPermissionGranted").invoke(null) as? Boolean ?: false
    }.getOrDefault(false)

    /** init 需要 Context；为避免静态持有，调用方先 bind(context)。 */
    @Volatile private var contextOrNull: Context? = null
    fun bind(context: Context) { contextOrNull = context.applicationContext }

    fun state(context: Context): State {
        if (!installed(context)) return State.NOT_INSTALLED
        val c = clazz() ?: return State.NOT_INSTALLED
        val init = runCatching { c.getMethod("init", Context::class.java).invoke(null, context.applicationContext) }.isSuccess
        if (!init) return State.NOT_ACTIVATED
        val granted = runCatching { c.getMethod("isPermissionGranted").invoke(null) as? Boolean ?: false }.getOrDefault(false)
        return if (granted) State.READY else State.PERMISSION_REQUIRED
    }

    fun activationHint(): String =
        "设备需无账号（设置 → 密码与账号 → 移除全部账号），再用 Shizuku 激活或 adb shell dpm set-device-owner；激活后可重新登录账号。"
}
