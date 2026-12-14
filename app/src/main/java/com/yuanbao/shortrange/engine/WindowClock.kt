package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.AccessRule
import com.yuanbao.shortrange.verify.SignatureVerifier

/**
 * 放行窗口时钟（ADR-0030）：把中转仓下发的墙钟时间窗编译成本机单调时钟窗口。
 *
 * 借鉴 KlayPeter/Halt（MIT）`enforcement/Enforcer.kt` 的 elapsedRealtime 计时，
 * 与 zspro/stopscrolling（MIT）`service/TimeChangeReceiver.kt` 的墙钟/单调钟差值校验。
 * 纯 Kotlin、不碰 Android 对象，可 JVM 单测；改系统时间、切时区、重启都不能续命。
 * 全程不使用 VpnService —— 宿主 VPN 常驻用于科学上网，Android 只允许一个 VPN。
 */
object WindowClock {
    /** 编译后的一个「包 → 到期单调时刻」窗口。 */
    data class ActiveWindow(
        val ruleId: String,
        val pkg: String,
        val startWallMs: Long,
        val expireWallMs: Long,
        val expireElapsedMs: Long,
        val durationMs: Long,
        val risk: String = ""
    )

    /** 改表判定阈值：墙钟增量与单调钟增量偏差超过 60s 即视为有人动了系统时间。 */
    const val DRIFT_TOLERANCE_MS = 60_000L

    /**
     * 把 hand.rules 展开成逐包窗口。
     * expireElapsed = nowElapsed + (until - nowWall)：只算「还剩多久」，与墙钟绝对值无关。
     */
    fun compile(rules: List<AccessRule>, nowWallMs: Long, nowElapsedMs: Long): List<ActiveWindow> {
        val out = mutableListOf<ActiveWindow>()
        for (r in rules) {
            val from = SignatureVerifier.untilMillis(r.from) ?: continue
            val until = SignatureVerifier.untilMillis(r.until) ?: continue
            if (until <= nowWallMs || until <= from) continue     // 已过期或非法窗口不复活
            val duration = r.durationMs.takeIf { it > 0 } ?: (until - from)
            for (pkg in r.packages) {
                if (pkg.isBlank()) continue
                out += ActiveWindow(
                    ruleId = r.id, pkg = pkg,
                    startWallMs = from, expireWallMs = until,
                    expireElapsedMs = nowElapsedMs + (until - nowWallMs),
                    durationMs = duration,
                    risk = r.riskLevel
                )
            }
        }
        // 同一包多规则取最晚到期，避免短窗口先触发强停把长窗口打断
        return out.groupBy { it.pkg }.values.map { g -> g.maxBy { it.expireElapsedMs } }
    }

    /** 合并快照规则窗口与「奖励密钥兑换」窗口：同一包取最晚到期，统一进精确闹钟结算。 */
    fun merge(vararg groups: List<ActiveWindow>): List<ActiveWindow> =
        groups.flatMap { it }.groupBy { it.pkg }.values.map { g -> g.maxBy { it.expireElapsedMs } }

    /** 已经到期的窗口（tolerance 用于「提前 N ms 结算」，0 表示到点即杀）。 */
    fun due(windows: List<ActiveWindow>, nowElapsedMs: Long, toleranceMs: Long = 0L): List<ActiveWindow> =
        windows.filter { it.expireElapsedMs <= nowElapsedMs + toleranceMs }

    fun remainingMs(w: ActiveWindow, nowElapsedMs: Long): Long =
        (w.expireElapsedMs - nowElapsedMs).coerceAtLeast(0L)

    /** 墙钟跳变但单调钟没走 ⇒ 改表。宁可误封不可漏封：返回 true 时立刻结算当前窗口。 */
    fun reconcile(prevWall: Long, prevElapsed: Long, nowWall: Long, nowElapsed: Long): Boolean {
        if (prevWall <= 0L || prevElapsed <= 0L || nowElapsed < prevElapsed) return false
        val wallDelta = nowWall - prevWall
        val elapsedDelta = nowElapsed - prevElapsed
        return kotlin.math.abs(wallDelta - elapsedDelta) > DRIFT_TOLERANCE_MS
    }
}
