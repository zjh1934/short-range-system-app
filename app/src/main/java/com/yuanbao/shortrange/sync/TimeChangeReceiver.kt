package com.yuanbao.shortrange.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yuanbao.shortrange.engine.ClockGuard

/** 改系统时间时立刻做一次时钟跳变检测并补拉快照（不改系统时间就不需要）。 */
class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_TIME_CHANGED && intent?.action != Intent.ACTION_TIMEZONE_CHANGED) return
        ClockGuard.check(context.applicationContext)
        SyncWorker.enqueue(context.applicationContext)
    }
}
