package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.AccessRule
import com.yuanbao.shortrange.data.HandState
import com.yuanbao.shortrange.verify.SignatureVerifier
import org.junit.Assert.*
import org.junit.Test

class HandPolicyTest {
    private val pkg = "com.ss.android.ugc.aweme"
    private val from = "2026-12-14T20:00:00Z"
    private val until = "2026-12-14T22:00:00Z"
    private fun ms(h: Int): Long =
        SignatureVerifier.untilMillis("2026-12-14T" + "%02d".format(h) + ":00:00Z") ?: 0L
    private val rule = AccessRule(id = "rule-1", packages = listOf(pkg), from = from, until = until, reason = "审核通过")

    @Test fun `未激活时任何包都不拦`() =
        assertTrue(HandPolicy.decide(pkg, HandState("block", listOf(rule)), setOf(pkg), Activation.NOT_BOUND, ms(21)) is HandPolicy.Verdict.Allow)

    @Test fun `名单未确认时不拦`() =
        assertTrue(HandPolicy.decide(pkg, HandState("block"), emptySet(), Activation.NO_POLICY, ms(21)) is HandPolicy.Verdict.Allow)

    @Test fun `放行规则窗口内允许`() {
        val v = HandPolicy.decide(pkg, HandState("block", listOf(rule)), setOf(pkg), Activation.ACTIVE, ms(21))
        assertEquals("rule-1", (v as HandPolicy.Verdict.Allow).ruleId)
    }

    @Test fun `窗口过期回落默认策略`() {
        val v = HandPolicy.decide(pkg, HandState("block", listOf(rule)), setOf(pkg), Activation.ACTIVE, ms(23))
        assertTrue(v is HandPolicy.Verdict.Block)
    }

    @Test fun `默认允许时不受管包放行`() =
        assertTrue(HandPolicy.decide("com.tencent.mm", HandState("allow"), setOf(pkg), Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Allow)

    @Test fun `默认封禁时受管包拦下`() =
        assertTrue(HandPolicy.decide(pkg, HandState("block"), setOf(pkg), Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Block)

    @Test fun `名单为空绝不拦`() =
        assertTrue(HandPolicy.decide(pkg, HandState("block"), emptySet(), Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Allow)

    @Test fun `系统白名单永不拦`() =
        assertTrue(HandPolicy.decide("com.android.dialer", HandState("block"), setOf("com.android.dialer"), Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Allow)

    @Test fun `改时间仍然拦`() =
        assertTrue(HandPolicy.decide(pkg, HandState("allow"), setOf(pkg), Activation.ACTIVE, ms(21), clockSkew = true) is HandPolicy.Verdict.Block)

    // ADR-0028：执行端唯一判定点，补上新语义边界
    @Test fun `默认允许时受管包仍拦`() =
        assertTrue(HandPolicy.decide(pkg, HandState("allow"), setOf(pkg), Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Block)

    @Test fun `默认允许时放行规则窗口内放行`() =
        assertEquals("rule-1", (HandPolicy.decide(pkg, HandState("allow", listOf(rule)), setOf(pkg),
            Activation.ACTIVE, ms(21)) as HandPolicy.Verdict.Allow).ruleId)

    @Test fun `验签解封窗口内放行`() =
        assertTrue(HandPolicy.decide(pkg, HandState("allow"), setOf(pkg), Activation.ACTIVE,
            ms(23), unlocked = setOf(pkg)) is HandPolicy.Verdict.Allow)

    @Test fun `规则过期且无解封窗口时受管包回封`() =
        assertTrue(HandPolicy.decide(pkg, HandState("allow", listOf(rule)), setOf(pkg),
            Activation.ACTIVE, ms(23)) is HandPolicy.Verdict.Block)

    @Test fun `默认封禁时非受管包也拦`() =
        assertTrue(HandPolicy.decide("com.tencent.mm", HandState("block"), setOf(pkg),
            Activation.ACTIVE, ms(21)) is HandPolicy.Verdict.Block)

    @Test fun `受管集合含规则包名`() =
        assertTrue(HandPolicy.managedOf(emptyList(), listOf(rule)).contains(pkg))
}
