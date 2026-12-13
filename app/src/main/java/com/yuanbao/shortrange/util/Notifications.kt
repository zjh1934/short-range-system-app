package com.yuanbao.shortrange.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.yuanbao.shortrange.MainActivity
import com.yuanbao.shortrange.R

/** 渠道分级 + 全屏 intent 兜底。借鉴 stopscrolling/Notifications.kt 与 Halt/Notifier.kt（MIT）。 */
object Notifications {
    const val CHANNEL_GUARD = "guard_status"        // 静默常驻
    const val CHANNEL_TASK = "task_alert"           // 高优先级 / 全屏 intent
    const val CHANNEL_REVIEW = "review_result"
    const val CHANNEL_WARN = "guard_health"         // 守护失效提醒
    const val ID_GUARD = 1001
    const val ID_TASK = 1002
    const val ID_REVIEW = 1003
    const val ID_WARN = 1004
    const val ID_SYNC = 1005

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        fun make(id: String, name: String, importance: Int, desc: String) {
            if (nm.getNotificationChannel(id) != null) return
            nm.createNotificationChannel(NotificationChannel(id, name, importance).apply {
                description = desc; setShowBadge(false)
            })
        }
        // 渠道重要性决定 FGS 是否被纳入后台管控：任务提醒必须 IMPORTANCE_HIGH
        make(CHANNEL_GUARD, "守护状态", NotificationManager.IMPORTANCE_LOW, "常驻守护状态与剩余时间")
        make(CHANNEL_TASK, "系统任务", NotificationManager.IMPORTANCE_HIGH, "任务发布与截止时间提醒")
        make(CHANNEL_REVIEW, "验收结果", NotificationManager.IMPORTANCE_DEFAULT, "审核通过或驳回")
        make(CHANNEL_WARN, "守护异常", NotificationManager.IMPORTANCE_HIGH, "权限或服务失效时提醒")
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun guardNotification(context: Context, title: String, text: String) = NotificationCompat.Builder(context, CHANNEL_GUARD)
        .setSmallIcon(R.drawable.ic_system)
        .setContentTitle(title).setContentText(text)
        .setOngoing(true).setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(openApp(context)).build()

    /** 全屏 intent：targetSdk 29+ 需 USE_FULL_SCREEN_INTENT；设备锁定时覆盖锁屏显示 Activity。 */
    fun taskNotification(context: Context, title: String, text: String, fullScreen: Boolean = true) =
        NotificationCompat.Builder(context, CHANNEL_TASK)
            .setSmallIcon(R.drawable.ic_system)
            .setContentTitle(title).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(context))
            .apply { if (fullScreen) setFullScreenIntent(openApp(context), true) }
            .build()

    fun simple(context: Context, channel: String, title: String, text: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_system)
            .setContentTitle(title).setContentText(text)
            .setPriority(if (channel == CHANNEL_WARN) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openApp(context)).build()

    fun notify(context: Context, id: Int, notification: android.app.Notification) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < 33 || nm.areNotificationsEnabled()) runCatching { nm.notify(id, notification) }
    }
}
