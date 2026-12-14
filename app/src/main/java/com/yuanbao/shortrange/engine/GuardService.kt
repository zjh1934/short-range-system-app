package com.yuanbao.shortrange.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.yuanbao.shortrange.MainActivity
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.util.Notifications
import com.yuanbao.shortrange.data.LogBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 借鉴 zspro/stopscrolling 的 GuardAccessibilityService.kt（MIT，2026-10）：
 * 无障碍事件探前台、按包名防抖、无障碍服务豁免后台启动 Activity。
 * 适配点：决策交给纯函数 Enforcer，解锁窗口只认验签通过的包名；
 * 连接时尝试拉起守护 FGS（系统拒绝则静默，由 MainActivity 前台补拉）。
 */
class GuardService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lastTriggerAt = HashMap<String, Long>()
    private lateinit var overlay: OverlayController

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            eventTypes = eventTypes or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        }
        overlay = OverlayController(this)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this); SyncWorker.enqueue(this)
        com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(this)
        GuardHealthWorker.schedule(this)
        GuardianService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (pkg == packageName || pkg == "com.android.systemui") return
        if (event.className?.toString()?.startsWith("android.") == true) return
        handle(pkg)
    }

    private fun handle(pkg: String) {
        scope.launch {
            val store = SyncStore(applicationContext)
            // ADR-0016：未绑定 / 名单未确认 ⇒ 直接返回，绝不踢 HOME、绝不盖遮罩
            val activation = store.activation()
            if (activation != Activation.ACTIVE) return@launch
            val snap = store.snapshot()
            val unlocked = snap?.unlocks
                ?.filter { it.id in store.verifiedUnlockIds() }
                ?.flatMap { it.packages }?.toSet() ?: emptySet()
            val nowWall = System.currentTimeMillis()
            store.pruneWindows(nowWall)
            val d = Enforcer.decide(
                GuardInput(
                    foregroundPackage = pkg,
                    snapshot = snap,
                    unlockedPackages = unlocked,
                    unlockWindows = store.unlockWindows(),
                    nowWallMs = nowWall,
                    clockSkew = ClockGuard.check(applicationContext),
                    lastKnownManaged = store.lastKnownManaged(),
                    localManaged = store.managedPackages(),
                    activation = activation
                )
            )
            if (d is Decision.Block) {
                val now = SystemClock.elapsedRealtime()
                if (now - (lastTriggerAt[pkg] ?: 0L) < 3_000L) return@launch
                lastTriggerAt[pkg] = now
                LogBook.append(applicationContext, "block", pkg = pkg, detail = "系统之手执行封禁", version = snap?.version ?: 0)
                performGlobalAction(GLOBAL_ACTION_HOME)
                overlay.show(
                    title = "叮——封禁生效",
                    subtitle = snap?.tasks?.firstOrNull { it.status == "issued" }?.title
                        ?: "完成系统任务并通过审核后解封",
                    actionLabel = "返回系统面板",
                    onAction = { startActivity(Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                )
            }
        }
    }

    override fun onInterrupt() {}
}
