package com.yuanbao.shortrange.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.yuanbao.shortrange.MainActivity
import com.yuanbao.shortrange.data.HandState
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
 * ADR-0028 适配点：决策统一交给 HandPolicy（系统之手唯一执行点），
 * 放行规则与验签解封窗口都会真正生效；旧 Enforcer 只留作离线回落纯函数。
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
                LogBook.append(applicationContext, "block", pkg = pkg,
                    detail = "系统之手执行封禁：" + v.reason, version = snap?.version ?: 0)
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
