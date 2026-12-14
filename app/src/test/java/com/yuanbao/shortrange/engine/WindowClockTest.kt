package com.yuanbao.shortrange.engine

import com.yuanbao.shortrange.data.AccessRule
import com.yuanbao.shortrange.verify.SignatureVerifier
import org.junit.Assert.*
import org.junit.Test

/** ADR-0030：单调钟窗口编译、到点结算、防改表结算的纯函数边界（借鉴 Halt 的 EnforcerTest 写法）。 */
class WindowClockTest {
    private val nowWall = SignatureVerifier.untilMillis("2026-12-14T20:00:00+08:00")!!
    private val nowElapsed = 900_000L
    private val from = "2026-12-14T20:00:00+08:00"

    private fun rule(id: String, until: String, pkgs: List<String>, duration: Long = 0L) =
        AccessRule(id = id, packages = pkgs, from = from, until = until,
            reason = "审核通过", durationMs = duration, riskLevel = "high")

    @Test fun `窗口按包展开并换算成单调钟到期点`() {
        val w = WindowClock.compile(listOf(rule("r1", "2026-12-14T20:30:00+08:00", listOf("a", "b"), 30 * 60_000L)),
            nowWall, nowElapsed)
        assertEquals(2, w.size)
        assertTrue(w.all { it.expireElapsedMs == nowElapsed + 30 * 60_000L })
        assertTrue(w.all { it.durationMs == 30 * 60_000L })
        assertTrue(w.all { it.risk == "high" })
    }

    @Test fun `未开始与已过期的规则都不复活`() {
        val past = rule("past", "2026-12-14T19:00:00+08:00", listOf("x"))
        assertTrue(WindowClock.compile(listOf(past), nowWall, nowElapsed).isEmpty())
    }

    @Test fun `同一包多规则取最晚到期`() {
        val short = rule("r1", "2026-12-14T20:10:00+08:00", listOf("a"))
        val long = rule("r2", "2026-12-14T20:40:00+08:00", listOf("a"))
        val w = WindowClock.compile(listOf(short, long), nowWall, nowElapsed)
        assertEquals(1, w.size)
        assertEquals("r2", w[0].ruleId)
    }

    @Test fun `到点即结算且剩余归零`() {
        val w = WindowClock.compile(listOf(rule("r1", "2026-12-14T20:30:00+08:00", listOf("a"))),
            nowWall, nowElapsed)
        assertTrue(WindowClock.due(w, nowElapsed + 10 * 60_000L).isEmpty())
        assertEquals(10 * 60_000L, WindowClock.remainingMs(w[0], nowElapsed + 20 * 60_000L))
        assertEquals(1, WindowClock.due(w, nowElapsed + 30 * 60_000L).size)
        assertEquals(0L, WindowClock.remainingMs(w[0], nowElapsed + 31 * 60_000L))
    }

    @Test fun `墙钟跳变但单调钟没走判为改表`() {
        assertTrue(WindowClock.reconcile(nowWall, nowElapsed, nowWall + 86_400_000L, nowElapsed + 5_000L))
        assertFalse(WindowClock.reconcile(nowWall, nowElapsed, nowWall + 5_000L, nowElapsed + 5_000L))
        assertFalse(WindowClock.reconcile(0L, 0L, nowWall, nowElapsed))
    }

    @Test fun `duration 缺省时按窗口长度反推`() {
        val w = WindowClock.compile(listOf(rule("r1", "2026-12-14T20:25:00+08:00", listOf("a"))),
            nowWall, nowElapsed)
        assertEquals(25 * 60_000L, w[0].durationMs)
    }
}
