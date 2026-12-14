package com.yuanbao.shortrange.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

/**
 * 到期精确闹钟（ADR-0030）：与 Halt 风格的 1s ticker 组成「双触发」，
 * AlarmManager 由系统投递，前台进程被杀/Doze 也不会把到期拖到十几分钟。
 * 借鉴 zspro/stopscrolling 的 `GuardWatchdogReceiver.schedule()` 写法，
 * 但改用 ELAPSED_REALTIME_WAKEUP 精确闹钟（那个项目只是周期自检）。
 * 不使用 WorkManager 做到期（最短 15 分钟、Doze 漂移可达小时级）。
 */
object WindowAlarm {
    private const val REQ = 3001

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx.applicationContext, REQ,
        Intent(ctx.applicationContext, ExpireReceiver::class.java).setAction(ExpireReceiver.ACTION_EXPIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** 只排最近一个到期点；到期接收器结算后再排下一个。 */
    fun scheduleNext(ctx: Context, windows: List<WindowClock.ActiveWindow>) {
        val am = ctx.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(ctx)
        val now = SystemClock.elapsedRealtime()
        val next = windows.map { it.expireElapsedMs }.filter { it > now }.minOrNull()
        if (next == null) { am.cancel(pi); return }
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || runCatching {
            am.canScheduleExactAlarms()
        }.getOrDefault(false)
        runCatching {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, pi)
            else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, pi)
        }
    }

    fun cancel(ctx: Context) {
        val am = ctx.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(pending(ctx))
    }
}
