package com.yuanbao.shortrange.engine

import android.content.Context
import android.content.pm.PackageManager

/**
 * L1 Shizuku 软接入：用反射探活，不引入额外依赖，避免把可选高权限变成硬依赖。
 * 参考 ithelp《Day 8/9 把 Shizuku 接进专案》与《Shizako API 使用指南》：
 * pingBinder() 只代表服务在跑，checkSelfPermission() 才代表授权；
 * 授权按 UID + 应用签名绑定，所以 ADR-0007 的固定签名是它的前提，换签名要重新授权。
 */
object ShizukuBackend {
    private const val SHIZUKU_CLASS = "rikka.shizuku.Shizuku"
    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    enum class State { NOT_INSTALLED, NOT_RUNNING, PERMISSION_REQUIRED, READY }

    private fun clazz() = runCatching { Class.forName(SHIZUKU_CLASS) }.getOrNull()

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PKG, 0); true
    }.getOrDefault(false)

    fun ping(): Boolean = runCatching {
        clazz()?.getMethod("pingBinder")?.invoke(null) as? Boolean ?: false
    }.getOrDefault(false)

    fun permissionGranted(): Boolean = runCatching {
        val c = clazz() ?: return false
        val r = c.getMethod("checkSelfPermission").invoke(null) as Int
        r == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun state(context: Context): State = when {
        !installed(context) && clazz() == null -> State.NOT_INSTALLED
        !ping() -> State.NOT_RUNNING
        !permissionGranted() -> State.PERMISSION_REQUIRED
        else -> State.READY
    }

    /** 请求授权；结果由 Shizuku 的 listener 回调，下次 refresh 时状态自然更新。 */
    fun requestPermission(requestCode: Int = 1001): Boolean = runCatching {
        val c = clazz() ?: return false
        c.getMethod("requestPermission", Int::class.javaPrimitiveType).invoke(null, requestCode)
        true
    }.getOrDefault(false)
}
