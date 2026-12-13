package com.yuanbao.shortrange.engine

import org.junit.Assert.*
import org.junit.Test

/** 激活闸门纯函数单测：未绑定/无名单绝不进入拦截分支。 */
class ActivationTest {
    @Test fun `无令牌一律未绑定`() {
        assertEquals(Activation.NOT_BOUND, ActivationGate.of(false, listOf("com.a")))
        assertEquals(Activation.NOT_BOUND, ActivationGate.of(false, emptyList()))
    }
    @Test fun `有令牌但名单为空是待确认名单`() =
        assertEquals(Activation.NO_POLICY, ActivationGate.of(true, emptyList()))
    @Test fun `令牌与名单齐备才激活`() =
        assertEquals(Activation.ACTIVE, ActivationGate.of(true, listOf("com.a")))
    @Test fun `指引不含工程术语`() {
        assertFalse(ActivationGate.hint(Activation.NOT_BOUND).contains("ETag"))
        assertFalse(ActivationGate.hint(Activation.NOT_BOUND).contains("token"))
        assertTrue(ActivationGate.hint(Activation.NO_POLICY).contains("不会封禁"))
    }
}
