package com.yuanbao.shortrange.sync

/** 唤醒节流：纯函数可单测。伪造推送最多让 APP 多拉一次 304，不产生任何授权。 */
object WakeThrottle {
    const val MIN_INTERVAL_MS = 30_000L
    fun shouldSync(lastAtMs: Long, nowMs: Long, minIntervalMs: Long = MIN_INTERVAL_MS): Boolean =
        nowMs - lastAtMs >= minIntervalMs
}
