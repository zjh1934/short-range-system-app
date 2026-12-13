package com.yuanbao.shortrange.engine

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yuanbao.shortrange.util.Notifications
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * 常驻前台服务：唯一目的是抬高进程优先级，别让系统把无障碍服务连带杀掉。
 * 借鉴 KlayPeter/Halt 的 GuardianService.kt（MIT）；specialUse 类型 + START_STICKY。
 *
 * 适配点：通知渠道 IMPORTANCE_HIGH 分离、协程 scope 有明确生命周期、
 * 不在 startForeground 之后再 startService（递归自启会被判异常进程）、
 * 由前台可见的 MainActivity 或无障碍服务连接时启动（Android 15 后台启动 FGS 限制）。
 */
class GuardianService : Service() {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, _ -> runCatching { stopSelf() } }
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.ensureChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching {
            ServiceCompat.startForeground(
                this, Notifications.ID_GUARD,
                Notifications.guardNotification(this, "系统面板 · 执行中", "任务公告与封禁策略正在生效"),
                type
            )
        }
        return START_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        /** 可重复调用；系统因后台限制拒绝时静默失败，由自检 worker 提醒用户。 */
        fun start(context: Context) = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, GuardianService::class.java))
        }.isSuccess
    }
}
