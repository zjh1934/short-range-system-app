package com.yuanbao.shortrange.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yuanbao.shortrange.engine.GuardHealthWorker

/** 只重建 WorkManager 调度，不直接启动 dataSync 前台服务（Android 15 已禁止 BOOT_COMPLETED 这么干）。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            SyncWorker.schedule(context.applicationContext)
            SyncWorker.enqueue(context.applicationContext)
            GuardHealthWorker.schedule(context.applicationContext)
        }
    }
}
