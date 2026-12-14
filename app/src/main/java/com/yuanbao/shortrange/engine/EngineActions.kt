package com.yuanbao.shortrange.engine

import android.content.Context
import android.os.SystemClock
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.RefreshBus
import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.util.Notifications

/**
 * 执行端编排（ADR-0030）：把「放行多久 / 到期强杀 / 打不开」收成一个入口。
 *
 * 借鉴 KlayPeter/Halt（MIT）GuardService.block() 的「遮罩 → 延迟踢 HOME → 回收后台」执行序，
 * 与 zspro/stopscrolling（MIT）GuardDeviceAdminReceiver / GuardWatchdogReceiver 的
 * 「能力探测 + 降级 + 双触发」结构；硬拦截用 Shizuku 的 shell 级 API（见 ShizukuExecutor）。
 *
 * 全程不使用 VpnService：宿主的 VPN 常驻用于科学上网，Android 同一时刻只允许一个 VPN。
 * 执行序固定为：盖遮罩 → 回桌面 → 强停并隐藏/挂起 → 清窗口 → 重排闹钟 → 写日志。
 */
object EngineActions {

    /** 同步到新快照后：编译单调钟窗口、解冻当前生效的包、排精确闹钟。 */
    fun onSnapshot(ctx: Context, snap: Snapshot) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val windows = WindowClock.merge(
            WindowClock.compile(snap.hand.rules, nowWall, nowElapsed),
            rewardWindows(SyncStore(ctx).unlockWindows(), nowWall, nowElapsed)
        )
        WindowStore.save(ctx, windows)
        // 放行窗口开启必须先解冻再允许启动：顺序写反会出现「窗口内点开没反应」
        val active = windows.filter { it.startWallMs <= nowWall && it.expireElapsedMs > nowElapsed }
        if (active.isNotEmpty()) ShizukuExecutor.grantWindow(ctx, active.map { it.pkg }.toSet())
        SyncStore(ctx).pruneWindows(nowWall)
        WindowAlarm.scheduleNext(ctx, windows)
        settleNow(ctx)
    }

    /** 把「对话发奖 → 兑换」写入的墙钟窗口表编成单调钟窗口，否则用户停留不动就没人强杀。 */
    private fun rewardWindows(windows: Map<String, Long>, nowWall: Long, nowElapsed: Long) =
        windows.filterValues { it > nowWall }.map { (pkg, until) ->
            WindowClock.ActiveWindow(
                ruleId = "reward", pkg = pkg, startWallMs = nowWall, expireWallMs = until,
                expireElapsedMs = nowElapsed + (until - nowWall),
                durationMs = until - nowWall, risk = "reward"
            )
        }

    /** 兑换成功后立刻排到期闹钟；与 onSnapshot 共用同一套结算，避免两条窗口链路分家。 */
    fun onRewardApplied(ctx: Context, applied: List<Pair<String, Long>>) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val rules = WindowStore.load(ctx).filter { it.ruleId != "reward" && it.expireElapsedMs > nowElapsed }
        val reward = applied.map { (pkg, until) ->
            WindowClock.ActiveWindow("reward", pkg, nowWall, until,
                nowElapsed + (until - nowWall), until - nowWall, "reward")
        }
        val windows = WindowClock.merge(rules, reward)
        WindowStore.save(ctx, windows)
        ShizukuExecutor.grantWindow(ctx, applied.map { it.first }.toSet())
        WindowAlarm.scheduleNext(ctx, windows)
    }

    /**
     * 到点结算：由 1s ticker、精确闹钟、前台事件三处调用，天然幂等
     * （到期行结算后立刻从 WindowStore 移除，重复进来不会二次强停）。
     */
    fun settleNow(ctx: Context) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val windows = WindowStore.load(ctx)
        val due = WindowClock.due(windows, nowElapsed)
        if (due.isNotEmpty()) {
            val pkgs = due.map { it.pkg }.toSet()
            hardBlockNow(ctx, pkgs, "放行时间到")
            WindowStore.removeExpired(ctx, nowElapsed)
            SyncStore(ctx).pruneWindows(System.currentTimeMillis())
            LogBook.append(ctx, "window_expire",
                detail = "窗口到期，已强停并隐藏：" + pkgs.joinToString("、"),
                version = SyncStore(ctx).version(), code = 200)
            Notifications.ensureChannels(ctx)
            Notifications.notify(ctx, Notifications.ID_WARN,
                Notifications.simple(ctx, Notifications.CHANNEL_WARN,
                    "叮——放行时间到", "已收回 " + pkgs.size + " 个应用的放行窗口，到期即封。"))
            RefreshBus.bump()
        }
        WindowAlarm.scheduleNext(ctx, WindowStore.load(ctx))
    }

    /** 前台命中 Block 判定：软拦截 + 硬拦截一起上，不给「多任务划一下就回去」留洞。 */
    fun blockNow(ctx: Context, pkg: String, reason: String) {
        val svc = GuardService.current
        svc?.showRedeemGate(pkg, reason)
        svc?.kickHome()
        svc?.kickLoop()
        if (ShizukuBackend.state(ctx) == ShizukuBackend.State.READY) {
            ShizukuExecutor.hardBlock(ctx, setOf(pkg))
        }
        LogBook.append(ctx, "block", pkg = pkg, detail = "系统之手执行封禁：" + reason)
    }

    /** 硬拦截主体：forceStopPackage → 隐藏 → 挂起，任一层失败自动降级到下一层。 */
    private fun hardBlockNow(ctx: Context, pkgs: Set<String>, reason: String) {
        val svc = GuardService.current
        svc?.showRedeemGate(pkgs.firstOrNull() ?: "", reason)
        svc?.kickHome()
        svc?.kickLoop()
        ShizukuExecutor.hardBlock(ctx, pkgs)
        LogBook.append(ctx, "hard_block", detail = reason + "：" + pkgs.joinToString("、"))
    }

    /** 改系统时间/切时区/解锁时复核：判定改表就立刻结算，宁可误封不可漏封。 */
    fun reconcileAndSettle(ctx: Context) {
        val (prevWall, prevElapsed) = WindowStore.baseline(ctx)
        val tampered = WindowClock.reconcile(prevWall, prevElapsed,
            System.currentTimeMillis(), SystemClock.elapsedRealtime())
        if (tampered) {
            LogBook.append(ctx, "clock_tamper", detail = "检测到墙钟跳变，立即结算放行窗口")
            settleNow(ctx)
        } else {
            WindowAlarm.scheduleNext(ctx, WindowStore.load(ctx))
        }
    }
}
