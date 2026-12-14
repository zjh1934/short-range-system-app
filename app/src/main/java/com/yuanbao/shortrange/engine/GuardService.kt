package com.yuanbao.shortrange.engine

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.yuanbao.shortrange.data.HandState
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.util.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 执行端守护（ADR-0030 重写事件体）。
 *
 * 一手借鉴：
 * - zspro/stopscrolling（MIT）`service/GuardAccessibilityService.kt`：三重短路、
 *   按包名独立防抖、@Volatile current/isRunning、无障碍服务豁免后台启动 Activity；
 * - KlayPeter/Halt（MIT）`guard/GuardService.kt`：1s ticker 结算、屏幕熄灭/解锁复核、
 *   「判定交给纯函数，服务只喂输入执行输出」；
 * - 两层叠加出「放行窗口到点立刻强杀」：1s ticker + AlarmManager 精确闹钟双触发
 *   （借鉴 stopscrolling 的 GuardWatchdogReceiver，但用单调钟精确闹钟而非周期自检）。
 *
 * 全程不使用 VpnService：宿主 VPN 常驻用于科学上网，Android 只允许一个 VPN。
 * 决策唯一入口仍是 HandPolicy.decide；Enforcer 只留作离线回落纯函数。
 */
class GuardService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lastTriggerAt = HashMap<String, Long>()
    private lateinit var overlay: OverlayController
    private var ticker: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // 息屏/解锁都要复核一次窗口：借鉴 Halt 的 userPresentReceiver
            EngineActions.reconcileAndSettle(applicationContext)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = this
        serviceInfo = serviceInfo.apply {
            eventTypes = eventTypes or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        }
        overlay = OverlayController(this)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this); SyncWorker.enqueue(this)
        com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(this)
        GuardHealthWorker.schedule(this)
        GuardianService.start(this)
        runCatching {
            registerReceiver(screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
            })
        }
        // 服务重连时按已落库的快照恢复窗口与精确闹钟（进程被杀后不丢到期时刻）
        SyncStore(applicationContext).snapshot()?.let { EngineActions.onSnapshot(applicationContext, it) }
        startExpiryTicker()
    }

    /** 1s 单调钟 ticker：与精确闹钟双触发，防止 Doze/进程冻结把到期拖慢（Halt tick() 思路）。 */
    private fun startExpiryTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(1_000)
                runCatching { EngineActions.settleNow(applicationContext) }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (pkg == packageName || pkg == "com.android.systemui") return
        if (event.className?.toString()?.startsWith("android.") == true) return
        runCatching { EngineActions.settleNow(applicationContext) }
        handle(pkg)
    }

    private fun handle(pkg: String) {
        scope.launch {
            val store = SyncStore(applicationContext)
            // ADR-0016：未绑定 / 名单未确认 ⇒ 直接返回，绝不踢 HOME、绝不盖遮罩
            val activation = store.activation()
            if (activation != Activation.ACTIVE) return@launch
            val snap = store.snapshot()
            val hand = snap?.hand ?: HandState()
            val nowWall = System.currentTimeMillis()
            store.pruneWindows(nowWall)
            // 受管集合 = 锁策略 + 放行规则涉及的包 + 最后已知名单 + 系统名单镜像
            val managed = HandPolicy.managedOf(
                snap?.lockPolicy?.packages.orEmpty(), hand.rules, store.lastKnownManaged()
            ) + store.managedPackages()
            // 只把「已验签且窗口未过期」的包当解锁集合，过期立即回封
            val unlocked = store.unlockWindows().filterValues { it > nowWall }.keys
            val v = HandPolicy.decide(
                pkg = pkg, hand = hand, managed = managed, activation = activation,
                nowWallMs = nowWall, unlocked = unlocked,
                clockSkew = ClockGuard.check(applicationContext)
            )
            if (v is HandPolicy.Verdict.Block) {
                val now = SystemClock.elapsedRealtime()
                if (now - (lastTriggerAt[pkg] ?: 0L) < 3_000L) return@launch
                lastTriggerAt[pkg] = now
                EngineActions.blockNow(applicationContext, pkg, v.reason)
            }
        }
    }

    /**
     * ADR-0031 主交互：点开被管应用 → 就地弹「输令牌」闸门 → 从藏宝箱选卡或粘贴 →
     * 离线验签 → 写入放行窗口 → 撤遮罩 → 到点由 EngineActions 强杀。
     * 不后台 start Activity、不调系统输入法（官方 BAL / IME 限制 + Halt PinGate 自绘思路）。
     */
    fun showRedeemGate(pkg: String, reason: String) {
        mainHandler.post {
            val ctx = applicationContext
            val vault = com.yuanbao.shortrange.data.VaultStore(ctx)
            val nowSec = System.currentTimeMillis() / 1000
            val cards = vault.usable(nowSec).map { c ->
                Triple(c.id, c.label, c.grants.joinToString("、") {
                    it.first.substringAfterLast('.') + " " + it.second + " 分钟"
                }.take(60))
            }
            val snap = com.yuanbao.shortrange.data.SyncStore(ctx).snapshot()
            val task = snap?.tasks?.firstOrNull { it.status == "issued" || it.status == "in_progress" }
            val why = when (reason) {
                "MANAGED" -> "该应用不在放行窗口内。用一张系统签发的卡券换一段时间。"
                "CLOCK_SKEW" -> "检测到本机时间被改动，放行窗口已结算。"
                else -> "放行时间已到，封禁恢复。"
            }
            overlay.showRedeemGate(
                title = pkg.substringAfterLast('.').ifBlank { pkg },
                subtitle = why,
                cards = cards,
                onUse = { id -> redeemAtGate(vault.text(id), pkg, id) },
                onPaste = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val t = runCatching { cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }.getOrDefault("")
                    if (t.isBlank()) overlay.setGateMessage("剪贴板是空的，先复制对话里那串密钥")
                    else redeemAtGate(t.trim(), pkg, null)
                },
                onOpenPanel = {
                    overlay.remove()
                    runCatching {
                        startActivity(Intent(applicationContext, com.yuanbao.shortrange.MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    }
                },
                onLeave = { kickHome() },
                taskLabel = task?.let { "主线 · " + it.title },
                onSubmit = if (task == null) null else ({
                    overlay.remove()
                    runCatching {
                        startActivity(Intent(applicationContext, com.yuanbao.shortrange.MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra(com.yuanbao.shortrange.MainActivity.EXTRA_SUBMIT, task.id))
                    }
                })
            )
        }
    }

    /** 闸门兑换：先验签再落库，且密钥必须包含被拦的那个包（不能拿抖音卡开红果）。 */
    private fun redeemAtGate(text: String, targetPkg: String, markId: String?) {
        val ctx = applicationContext
        val out = RewardRedeemer.apply(ctx, text, targetPkg)
        if (!out.ok) { overlay.setGateMessage(out.message); return }
        if (markId != null) com.yuanbao.shortrange.data.VaultStore(ctx).markUsed(markId)
        com.yuanbao.shortrange.data.LogBook.append(ctx, "gate_redeem", pkg = targetPkg,
            detail = "闸门兑换成功：" + out.grants.joinToString("、") {
                it.packageName + " " + it.minutes + " 分钟" }, code = 200)
        overlay.remove()
        val mins = out.grants.firstOrNull { it.packageName == targetPkg }?.minutes ?: 0
        overlay.show("叮——已放行", targetPkg.substringAfterLast('.') +
            " 可用 " + mins + " 分钟，到点自动回封。现在点图标打开。", durationMs = 3_000L)
    }

    /** HOME 失败时 120ms 后补 BACK，不重试 HOME（stopscrolling 的二级回落）。 */
    fun kickHome() {
        mainHandler.post {
            val ok = performGlobalAction(GLOBAL_ACTION_HOME)
            if (!ok) mainHandler.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 120L)
        }
    }

    /** 没有 Shizuku 时循环压制：每 300ms 回桌面一次，直到用户息屏（报告第四章执行序）。 */
    fun kickLoop() {
        for (i in 1..3) mainHandler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, i * 300L)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        ticker?.cancel(); ticker = null
        runCatching { unregisterReceiver(screenReceiver) }
        current = null
        super.onDestroy()
    }

    companion object {
        @Volatile var current: GuardService? = null
            private set
        fun isRunning(): Boolean = current != null
    }
}
