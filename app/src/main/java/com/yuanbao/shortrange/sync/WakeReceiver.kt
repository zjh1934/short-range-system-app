package com.yuanbao.shortrange.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yuanbao.shortrange.engine.GuardHealthWorker
import com.yuanbao.shortrange.util.Notifications

/**
 * ntfy 唤醒链路（ADR-0002 落地）：ntfy Android 在收到消息时发
 * `io.heckel.ntfy.MESSAGE_RECEIVED` 广播（官方 Integrations / Automation apps 文档），
 * 我们只把它当作「去拉一次」的信号，消息内容不承载任何任务/解锁/授权语义。
 *
 * 伪造广播最多让 APP 做一次条件请求（大概率 304），所以 receiver 可 exported；
 * 仍校验 topic/base_url extras 与用户配置一致，并 30s 节流避免被刷。
 */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_MESSAGE_RECEIVED) return
        val ctx = context.applicationContext
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val configuredTopic = p.getString(KEY_TOPIC, "") ?: ""
        val topic = intent.getStringExtra("topic") ?: ""
        if (configuredTopic.isNotBlank() && topic != configuredTopic) return
        val configuredBase = p.getString(KEY_BASE_URL, "") ?: ""
        val base = intent.getStringExtra("base_url") ?: ""
        if (configuredBase.isNotBlank() && base != configuredBase) return

        val now = System.currentTimeMillis()
        if (!WakeThrottle.shouldSync(p.getLong(KEY_LAST_SYNC, 0L), now)) return
        p.edit().putLong(KEY_LAST_SYNC, now).apply()

        Notifications.ensureChannels(ctx)
        SyncWorker.enqueue(ctx)
        GuardHealthWorker.schedule(ctx)
    }

    companion object {
        const val ACTION_MESSAGE_RECEIVED = "io.heckel.ntfy.MESSAGE_RECEIVED"
        private const val PREFS = "wake_config"
        const val KEY_TOPIC = "topic"
        const val KEY_BASE_URL = "base_url"
        private const val KEY_LAST_SYNC = "last_sync"
    }
}
