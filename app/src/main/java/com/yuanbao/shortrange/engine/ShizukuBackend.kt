package com.yuanbao.shortrange.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Shizuku 授权入口（ADR-0025 接通）：改用官方 API 依赖，manifest 里声明
 * ShizukuProvider 后服务端才会把 binder 送进应用进程；再注册
 * addBinderReceivedListenerSticky / addRequestPermissionResultListener / addBinderDeadListener
 * 三个监听，授权结果自动刷新状态。之前只靠反射 Class.forName，binder 永远收不到，
 * 所以「授权入口接不到」是架构缺件，不是按钮没画。
 *
 * 官方流程：Provider 收 binder → checkSelfPermission → requestPermission →
 * 结果回调 → ShizukuBinderWrapper 包装系统服务（见 ShizukuExecutor）。
 */
object ShizukuBackend {
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 1001

    enum class State { NOT_INSTALLED, NOT_RUNNING, PERMISSION_REQUIRED, READY }

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PKG, 0); true
    }.getOrDefault(false)

    fun ping(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun permissionGranted(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun state(context: Context): State = when {
        !installed(context) -> State.NOT_INSTALLED
        !ping() -> State.NOT_RUNNING
        !permissionGranted() -> State.PERMISSION_REQUIRED
        else -> State.READY
    }

    /** 在 Application/Activity 早期注册一次；onChange 触发 UI 重查 state()。 */
    fun register(onChange: () -> Unit) {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky { onChange() }
            Shizuku.addBinderDeadListener { onChange() }
            Shizuku.addRequestPermissionResultListener { _, _ -> onChange() }
        }
    }

    /** 真正发起授权；binder 没到时先拉起 Shizuku 应用让服务跑起来。 */
    fun requestPermission(context: Context): Boolean {
        if (!installed(context)) {
            return runCatching {
                val i = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PKG)
                    ?: return false
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i); true
            }.getOrDefault(false)
        }
        if (!ping()) return openManager(context)
        return runCatching { Shizuku.requestPermission(REQUEST_CODE); true }.getOrDefault(false)
    }

    /** 直接打开 Shizuku 管理端（已授权应用列表 / 启动服务）。 */
    fun openManager(context: Context): Boolean = runCatching {
        val i = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PKG) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i); true
    }.getOrDefault(false)

    fun uid(): Int = runCatching { Shizuku.getUid() }.getOrDefault(-1)
}
