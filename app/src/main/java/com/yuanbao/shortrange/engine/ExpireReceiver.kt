package com.yuanbao.shortrange.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 放行窗口到期（ADR-0030）：精确闹钟到点直接结算，不靠前台服务轮询。
 * 借鉴 stopscrolling `TimeChangeReceiver` 的 goAsync + 协程写法；
 * 广播里只做「结算 + 重排闹钟」，不拉起前台服务（Android 15 后台启动 FGS 限制）。
 */
class ExpireReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_EXPIRE) return
        val ctx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { EngineActions.settleNow(ctx) }
            finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_EXPIRE = "com.yuanbao.shortrange.WINDOW_EXPIRE"
    }
}
