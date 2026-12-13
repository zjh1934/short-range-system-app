package com.yuanbao.shortrange.engine

/**
 * 权限后端选择：纯函数，可 JVM 单测（借鉴 AppLock 的 BackendServiceManager 与 Halt 的纯函数思路）。
 * 降级链 L2(DO) → L1(Shizuku) → L0(无障碍) → NONE(仅通知兜底，默认态是锁)。
 */
enum class Backend { L2_DEVICE_OWNER, L1_SHIZUKU, L0_ACCESSIBILITY, NONE }

object BackendManager {
    fun select(deviceOwner: Boolean, shizuku: Boolean, accessibility: Boolean): Backend = when {
        deviceOwner -> Backend.L2_DEVICE_OWNER
        shizuku -> Backend.L1_SHIZUKU
        accessibility -> Backend.L0_ACCESSIBILITY
        else -> Backend.NONE
    }

    fun label(b: Backend): String = when (b) {
        Backend.L2_DEVICE_OWNER -> "设备所有者 · 可隐藏受管应用"
        Backend.L1_SHIZUKU -> "Shizuku · 精确探测顶层 Activity"
        Backend.L0_ACCESSIBILITY -> "无障碍服务 · 事件驱动拦截"
        Backend.NONE -> "守护失效 · 仅通知提醒"
    }
}
