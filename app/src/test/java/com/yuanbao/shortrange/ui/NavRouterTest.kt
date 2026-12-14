package com.yuanbao.shortrange.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * ADR-0032「模拟使用这个软件」：把一次真实使用序列写成可执行断言，
 * 而不是看静态截图。每一步都是用户会点/会按的动作，断言界面层级与返回行为。
 * 用户明确报过「点了导航栏返回键直接退出」「一层压一层」，这里逐条复现并钉死。
 */
class NavRouterTest {
    private var now = 100_000L
    private fun press(s: NavState): Pair<NavState, BackResult> {
        now += 300L
        return NavRouter.back(s, now)
    }

    @Test fun `一次完整使用序列 返回键永不误退出`() {
        var s = NavState()
        val trace = mutableListOf<String>()

        // 打开 APP → 默认面板（ADR-0036 / B24）
        trace += "面板:" + s.dest
        // 点底栏「藏宝箱」
        s = NavRouter.go(s, Dest.VAULT); trace += "宝箱:" + s.dest
        // 点「粘贴新卡」进二级页
        s = NavRouter.open(s, Detail.REDEEM_INPUT); trace += "粘贴:" + s.detail
        // 按系统返回：回宝箱，不退出
        val r1 = press(s); s = r1.first
        assertEquals(BackResult.Consumed, r1.second)
        assertEquals(Dest.VAULT, s.dest); assertNull(s.detail); trace += "返回→宝箱"
        // 再按返回：回默认面板，不退出
        val r2 = press(s); s = r2.first
        assertEquals(BackResult.Consumed, r2.second)
        assertEquals(Dest.FEED, s.dest); trace += "返回→面板"
        // 面板按返回：只提示，不退出（用户核心痛点）
        val r3 = press(s); s = r3.first
        assertTrue(r3.second is BackResult.Toast); trace += "面板返回→提示"
        // 2 秒内再按才退出
        val r4 = press(s); s = r4.first
        assertEquals(BackResult.Exit, r4.second); trace += "双击→退出"

        assertEquals(listOf("面板:FEED", "宝箱:VAULT", "粘贴:REDEEM_INPUT",
            "返回→宝箱", "返回→面板", "面板返回→提示", "双击→退出"), trace)
    }

    @Test fun `超过两秒的两次返回不退出`() {
        var s = NavState()
        val a = press(s); s = a.first
        assertTrue(a.second is BackResult.Toast)
        now += 3000L
        val b = NavRouter.back(s, now)
        assertTrue(b.second is BackResult.Toast)
        assertNotEquals(BackResult.Exit, b.second)
    }

    @Test fun `重看引导按返回逐层回 不重建主壳也不退出`() {
        var s = NavRouter.go(NavState(), Dest.SETTINGS)
        s = NavRouter.setup(s, 0)
        s = NavRouter.setupStep(s, 2)          // 用户点了两步
        assertFalse(NavRouter.showBottomBar(s)) // 底栏不叠在引导上
        var r = press(s); s = r.first
        assertEquals(BackResult.Consumed, r.second); assertEquals(1, s.setupStep)
        r = press(s); s = r.first
        assertEquals(BackResult.Consumed, r.second); assertEquals(0, s.setupStep)
        r = press(s); s = r.first
        assertEquals(BackResult.Consumed, r.second); assertNull(s.detail)
        assertEquals(Dest.SETTINGS, s.dest)    // 回到原来的目的地，状态没被销毁
        r = press(s); s = r.first
        assertEquals(BackResult.Consumed, r.second); assertEquals(Dest.FEED, s.dest)
    }

    @Test fun `任何二级页都只有一层 重复打开不叠加`() {
        var s = NavRouter.open(NavState(), Detail.PANEL)
        s = NavRouter.open(s, Detail.SUBMISSION, "task-001")
        assertNotNull(s.detail); assertEquals("task-001", s.submitTaskId)
        val r = press(s); s = r.first
        assertEquals(BackResult.Consumed, r.second); assertNull(s.detail)
        assertTrue(NavRouter.showBottomBar(s))
    }

    @Test fun `底栏切换一律清掉二级页`() {
        var s = NavRouter.open(NavState(), Detail.BINDING)
        s = NavRouter.go(s, Dest.VAULT)
        assertNull(s.detail); assertEquals(Dest.VAULT, s.dest)
        assertFalse(s.lastBackMs != 0L)
    }

    @Test fun `连续按十次返回 只可能在默认面板双击时退出`() {
        var s = NavRouter.open(NavRouter.setup(NavRouter.go(NavState(), Dest.FEED), 3), Detail.PANEL)
        var exits = 0
        val seq = mutableListOf<BackResult>()
        // return@repeat 只从本次 lambda 返回、循环仍继续，会让「退出后又按」再计一次 Exit
        // （CI 49238907221 红灯真因）。真实用户退出即离开，必须真正 break。
        for (n in 0 until 10) {
            val r = press(s); s = r.first; seq += r.second
            if (r.second == BackResult.Exit) { exits++; break }
        }
        // 真实用户一旦退出就离开应用，不会再继续按；整条序列里退出只能出现一次，
        // 且它的前一个动作必须是「再按一次返回键退出」的提示，绝不可能是误退出。
        assertEquals(1, exits)
        val i = seq.indexOf(BackResult.Exit)
        assertTrue(i > 0)
        assertTrue(seq[i - 1] is BackResult.Toast)
        assertEquals(Dest.FEED, s.dest)
        assertNull(s.detail)
    }
}
