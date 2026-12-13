package com.yuanbao.shortrange.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeThrottleTest {
    @Test fun `首次唤醒放行`() = assertTrue(WakeThrottle.shouldSync(0L, 100_000L))
    @Test fun `30秒内重复唤醒被节流`() = assertFalse(WakeThrottle.shouldSync(100_000L, 110_000L))
    @Test fun `超过30秒放行`() = assertTrue(WakeThrottle.shouldSync(100_000L, 130_001L))
    @Test fun `时钟回拨不放行`() = assertFalse(WakeThrottle.shouldSync(200_000L, 100_000L))
}
