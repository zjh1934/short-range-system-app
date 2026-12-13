package com.yuanbao.shortrange.engine

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.view.accessibility.AccessibilityManager
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.util.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * 15 分钟自检：无障碍服务是不是还活着、用量统计/通知权限有没有被关。
 * 借鉴 KlayPeter/Halt 的 GuardHealthWorker.kt（MIT）；一小时最多提醒一次，不刷屏。
 *
 * 关键：WorkManager 属于后台，Android 15 起不能从这里启动前台服务；
 * 所以本 worker 只检查 + 发通知 + 重建调度，不调用 GuardianService.start。
 */
class GuardHealthWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        Notifications.ensureChannels(ctx)
        SyncWorker.schedule(ctx)                       // 兜底重建同步周期

        val accessibilityOk = runCatching {
            val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { it.resolveInfo?.serviceInfo?.packageName == ctx.packageName } ?: false
        }.getOrDefault(false)

        val usageOk = runCatching {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
                AppOpsManager.MODE_ALLOWED
        }.getOrDefault(true)                          // 本系统关键拦截靠无障碍，用量统计只是辅助

        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!accessibilityOk || !usageOk) {
            val last = prefs.getLong(KEY_LAST_ALERT, 0L)
            if (now - last > 60 * 60_000L) {
                prefs.edit().putLong(KEY_LAST_ALERT, now).apply()
                val title = if (!accessibilityOk) "叮——系统执行端失效" else "叮——终端权限被关闭"
                val text = if (!accessibilityOk)
                    "无障碍服务被系统关掉了，封禁现在不会生效。点一下重新开启。"
                else "没有使用情况访问，统计不会生效。点一下重新开启。"
                Notifications.notify(ctx, Notifications.ID_WARN, Notifications.simple(ctx, Notifications.CHANNEL_WARN, title, text))
            }
        } else {
            prefs.edit().remove(KEY_LAST_ALERT).apply()
        }
        Result.success()
    }

    companion object {
        const val WORK_NAME = "guard-health"
        private const val PREFS = "guard_health"
        private const val KEY_LAST_ALERT = "last_alert"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<GuardHealthWorker>(15, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
