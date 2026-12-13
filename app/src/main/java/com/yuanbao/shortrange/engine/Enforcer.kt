package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.Snapshot

/**
 * 纯函数状态机（借鉴 KlayPeter/Halt 的 Enforcer.kt，MIT）：不碰任何 Android 对象，规则可 JVM 单测。
 * 适配点：输入从「额度」换成「权威快照 + 已验签解锁窗口 + 单调时钟」，默认态是锁。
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
    val ignoredPackages: Set<String> = setOf("com.android.systemui"),
    val neverBlockPackages: Set<String> = setOf(
        "com.android.dialer", "com.android.mms", "com.android.settings", "com.yuanbao.shortrange"
    )
)

object Enforcer {
    fun decide(input: GuardInput): Decision {
        val pkg = input.foregroundPackage ?: return Decision.Allow
        if (pkg in input.ignoredPackages || pkg in input.neverBlockPackages) return Decision.Allow
        val snap = input.snapshot
        val managed = snap?.lockPolicy?.packages?.toSet() ?: emptySet()
        if (pkg !in managed) return Decision.Allow
        if (input.clockSkew) return Decision.Block(pkg, BlockReason.CLOCK_SKEW, null)
        if (snap == null) return Decision.Block(pkg, BlockReason.OFFLINE, null)
        if (pkg in input.unlockedPackages) return Decision.Allow
        val title = snap.tasks.firstOrNull { it.status == "issued" || it.status == "in_progress" }?.title
        return Decision.Block(pkg, BlockReason.MANAGED, title)
    }
}
