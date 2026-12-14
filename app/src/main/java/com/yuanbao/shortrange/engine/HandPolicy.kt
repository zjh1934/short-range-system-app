package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.AccessRule
import com.yuanbao.shortrange.data.HandState
import com.yuanbao.shortrange.verify.SignatureVerifier

/**
 * 系统之手（ADR-0017 / 0028）：「什么时候什么软件可以给宿主用」的**唯一执行点**。
 * GuardService 只调这里；Enforcer 保留为离线回落纯函数与单测向量，不再作为执行端。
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
        // ADR-0028：名单为空绝不拦（与 Enforcer 的激活闸门语义一致）
        if (managed.isEmpty()) return Verdict.Allow()
        // 放行规则命中且在时间窗内 ⇒ 系统允许（系统下发的规则必须真正生效）
        for (r in hand.rules) {
            if (p !in r.packages) continue
            val from = SignatureVerifier.untilMillis(r.from) ?: continue
            val until = SignatureVerifier.untilMillis(r.until) ?: continue
            if (nowWallMs >= from && nowWallMs < until) return Verdict.Allow(r.id)
        }
        // 已验签且未过期的限时解封窗口（GuardService 传入按窗口过滤后的包名）
        if (p in unlocked) return Verdict.Allow()
        // ADR-0028：受管名单默认拦，与 hand.default 无关；default=block 时非受管也拦
        if (p in managed) return Verdict.Block(p, "MANAGED")
        if (hand.default == "block") return Verdict.Block(p, "DEFAULT")
        return Verdict.Allow()
    }

    /** 受管集合：锁策略 + 所有放行规则涉及的包 + 最后已知名单，名单为空时绝不拦。 */
    fun managedOf(lockPackages: List<String>, rules: List<AccessRule>, lastKnown: Set<String> = emptySet()): Set<String> =
        (lockPackages + rules.flatMap { it.packages } + lastKnown).toSet()
}
