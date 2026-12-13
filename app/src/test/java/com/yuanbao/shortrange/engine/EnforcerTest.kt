package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.LockPolicy
import com.yuanbao.shortrange.data.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯函数边界测试，借鉴 Halt 的 EnforcerTest.kt（MIT）写法。 */
class EnforcerTest {
    private val managed = "com.ss.android.ugc.aweme"
    private val snap = Snapshot(version = 1, lockPolicy = LockPolicy(packages = listOf(managed)))

    private fun input(pkg: String? = managed, s: Snapshot? = snap, clockSkew: Boolean = false,
                      unlocked: Set<String> = emptySet(), windows: Map<String, Long> = emptyMap(),
                      nowWall: Long = 0L, activation: Activation = Activation.ACTIVE,
                      lastKnown: Set<String> = emptySet()) =
        GuardInput(pkg, s, unlockedPackages = unlocked, unlockWindows = windows, nowWallMs = nowWall,
            clockSkew = clockSkew, activation = activation, lastKnownManaged = lastKnown)

    @Test fun `永不受拦的拨号放行`() = assertTrue(Enforcer.decide(input("com.android.dialer")) is Decision.Allow)
    @Test fun `系统UI放行`() = assertTrue(Enforcer.decide(input("com.android.systemui")) is Decision.Allow)
    @Test fun `未受管应用放行`() = assertTrue(Enforcer.decide(input("com.tencent.mm")) is Decision.Allow)
    @Test fun `受管应用默认拦截`() {
        val d = Enforcer.decide(input())
        assertTrue(d is Decision.Block); assertEquals(BlockReason.MANAGED, (d as Decision.Block).reason)
    }
    @Test fun `验签通过的解锁窗口放行`() = assertTrue(Enforcer.decide(input(unlocked = setOf(managed), windows = mapOf(managed to 9_999_999_999L), nowWall = 1_000L)) is Decision.Allow)
    @Test fun `解锁窗口过期自动回锁`() = assertEquals(BlockReason.MANAGED, (Enforcer.decide(input(unlocked = setOf(managed), windows = mapOf(managed to 500L), nowWall = 1_000L)) as Decision.Block).reason)
    @Test fun `改系统时间时受管应用仍拦截`() = assertEquals(BlockReason.CLOCK_SKEW, (Enforcer.decide(input(clockSkew = true)) as Decision.Block).reason)
    // ADR-0016：离线回落只用最后已知受管名单，不再拦所有包
    @Test fun `已激活快照丢失时用最后已知名单拦受管包`() =
        assertEquals(BlockReason.MANAGED, (Enforcer.decide(input(s = null, lastKnown = setOf(managed))) as Decision.Block).reason)
    @Test fun `已激活快照丢失且无已知名单时放行`() =
        assertTrue(Enforcer.decide(input(s = null, lastKnown = emptySet())) is Decision.Allow)
    @Test fun `未绑定时任何包都不拦`() =
        assertTrue(Enforcer.decide(input(pkg = "com.tencent.mm", activation = Activation.NOT_BOUND)) is Decision.Allow)
    @Test fun `未绑定时连受管包也不拦`() =
        assertTrue(Enforcer.decide(input(activation = Activation.NOT_BOUND)) is Decision.Allow)
    @Test fun `名单未确认时受管快照也不拦`() =
        assertTrue(Enforcer.decide(input(s = snap, activation = Activation.NO_POLICY)) is Decision.Allow)
    @Test fun `无前台包放行`() = assertTrue(Enforcer.decide(input(pkg = null)) is Decision.Allow)
}
