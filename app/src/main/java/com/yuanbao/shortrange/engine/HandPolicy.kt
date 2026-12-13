package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.AccessRule
import com.yuanbao.shortrange.data.HandState
import com.yuanbao.shortrange.verify.SignatureVerifier

/**
 * 系统之手（ADR-0017）：「什么时候什么软件可以给宿主用」的唯一纯函数判定点。
 * 不碰 Android 对象、可 JVM 单测；判定结果由 GuardService 写进详细日志。
 */
object HandPolicy {
    sealed interface Verdict {
        data class Allow(val ruleId: String? = null) : Verdict
        data class Block(val packageName: String, val reason: String) : Verdict
    }

    fun decide(
        pkg: String?,
        hand: HandState,
        managed: Set<String>,
        activation: Activation,
        nowWallMs: Long = 0L,
        unlocked: Set<String> = emptySet(),
        clockSkew: Boolean = false,
        ignored: Set<String> = setOf("com.android.systemui"),
        neverBlock: Set<String> = setOf("com.android.dialer", "com.android.mms", "com.android.settings", "com.yuanbao.shortrange")
    ): Verdict {
        val p = pkg ?: return Verdict.Allow()
        if (p in ignored || p in neverBlock) return Verdict.Allow()
        // ADR-0016 激活闸门：未绑定 / 名单未确认一律不拦
        if (activation != Activation.ACTIVE) return Verdict.Allow()
        if (clockSkew) return Verdict.Block(p, "CLOCK_SKEW")
        // 放行规则命中且在时间窗内 ⇒ 系统允许
        for (r in hand.rules) {
            if (p !in r.packages) continue
            val from = SignatureVerifier.untilMillis(r.from) ?: continue
            val until = SignatureVerifier.untilMillis(r.until) ?: continue
            if (nowWallMs >= from && nowWallMs < until) return Verdict.Allow(r.id)
        }
        // 已验签的限时解封窗口
        if (p in unlocked) return Verdict.Allow()
        if (hand.default == "block" && p in managed) return Verdict.Block(p, "MANAGED")
        return Verdict.Allow()
    }

    /** 受管集合：锁策略 + 所有放行规则涉及的包 + 最后已知名单，名单为空时绝不拦。 */
    fun managedOf(lockPackages: List<String>, rules: List<AccessRule>, lastKnown: Set<String> = emptySet()): Set<String> =
        (lockPackages + rules.flatMap { it.packages } + lastKnown).toSet()
}
