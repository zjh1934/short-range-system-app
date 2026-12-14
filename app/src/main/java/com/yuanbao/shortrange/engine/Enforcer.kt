package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.Snapshot

/**
 * 离线回落纯函数（借鉴 KlayPeter/Halt 的 Enforcer.kt，MIT）：不碰任何 Android 对象，规则可 JVM 单测。
 * ADR-0028 起**不再是执行端**：GuardService 统一走 HandPolicy，否则 hand.rules 放行窗口会被忽略。
 * ADR-0016 适配点：激活闸门收口——未绑定/未确认名单时一律 Allow；
 * 已激活后异常回落只用「最后已知受管名单」，绝不因 snapshot 缺失而拦所有应用。
 */
enum class BlockReason { MANAGED, CLOCK_SKEW, OFFLINE }

sealed interface Decision {
    data object Allow : Decision
    data class Block(val packageName: String, val reason: BlockReason, val taskTitle: String?) : Decision
}

data class GuardInput(
    val foregroundPackage: String?,
    val snapshot: Snapshot?,
    val unlockedPackages: Set<String> = emptySet(),
    val clockSkew: Boolean = false,
    /** 已验签且未过期的解锁窗口：包名 → 到期墙钟毫秒。 */
    val unlockWindows: Map<String, Long> = emptyMap(),
    val nowWallMs: Long = 0L,
    /** ADR-0016：激活闸门。默认 ACTIVE 保持既有纯函数测试语义。 */
    val activation: Activation = Activation.ACTIVE,
    /** ADR-0016：快照解析失败时用于「已激活态回落锁定」的最后已知受管包。 */
    val lastKnownManaged: Set<String> = emptySet(),
    /** ADR-0025 改名不改语义：系统下发名单的本机镜像（SyncWorker 验签后写入），与快照名单合并。 */
    val localManaged: Set<String> = emptySet(),
    val ignoredPackages: Set<String> = setOf("com.android.systemui"),
    val neverBlockPackages: Set<String> = setOf(
        "com.android.dialer", "com.android.mms", "com.android.settings", "com.yuanbao.shortrange"
    )
)

object Enforcer {
    fun decide(input: GuardInput): Decision {
        val pkg = input.foregroundPackage ?: return Decision.Allow
        if (pkg in input.ignoredPackages || pkg in input.neverBlockPackages) return Decision.Allow
        // ADR-0016：未绑定 / 名单未确认 ⇒ 绝不拦截（真机误踢全部应用的根因修复点）
        if (input.activation != Activation.ACTIVE) return Decision.Allow
        if (input.clockSkew) return Decision.Block(pkg, BlockReason.CLOCK_SKEW, null)
        // 已验签窗口优先：窗口内放行，过期立刻回落
        val windowUntil = input.unlockWindows[pkg]
        if (windowUntil != null && windowUntil > input.nowWallMs) return Decision.Allow
        // 已激活态的离线回落：只用已知受管名单，名单为空则放行（不再 Block 全部）
        val managed = (input.snapshot?.lockPolicy?.packages?.toSet() ?: input.lastKnownManaged) + input.localManaged
        if (managed.isEmpty()) return Decision.Allow
        if (pkg !in managed) return Decision.Allow
        if (pkg in input.unlockedPackages && windowUntil == null) return Decision.Allow
        val title = input.snapshot?.tasks?.firstOrNull { it.status == "issued" || it.status == "in_progress" }?.title
        return Decision.Block(pkg, BlockReason.MANAGED, title)
    }
}
