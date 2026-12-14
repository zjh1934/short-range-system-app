package com.yuanbao.shortrange.ui

/**
 * 导航唯一真相（ADR-0032）：纯 Kotlin 状态机，不碰 Android / Compose，可 JVM 单测「模拟使用」。
 *
 * 之前的问题：返回逻辑写在 Compose `BackHandler` 里，而 manifest 没显式 opt-in 预测式返回，
 * 系统走 legacy 分发导致回调被旁路，导航栏返回键直接 finish Activity。
 * 现在由 Activity 层 `OnBackPressedCallback`（官方兼容入口）统一调 `NavRouter.back`，
 * 所有页面状态收进 `NavState`，不再有「多个 BackHandler 谁优先」的不可预测行为。
 */
enum class Dest { FEED, VAULT, SETTINGS }
enum class Detail { BINDING, PERMISSIONS, PANEL, SUBMISSION, REDEEM_INPUT, SETUP, MORE, APPS }

data class NavState(
    val dest: Dest = Dest.FEED,
    val detail: Detail? = null,
    val setupStep: Int = 0,
    val submitTaskId: String = "",
    val bindingExpandLogs: Boolean = false,
    val lastBackMs: Long = 0L
)

sealed interface BackResult {
    data object Consumed : BackResult
    data class Toast(val text: String) : BackResult
    data object Exit : BackResult
}

object NavRouter {
    private const val DOUBLE_BACK_MS = 2000L
    /** 终端态默认目的地：宿主主动打开先看「系统这次发了什么」（ADR-0036 / B24）。 */
    val DEFAULT_DEST: Dest = Dest.FEED

    /** 底部导航切换：一律清掉二级页，不允许「页面压页面」。 */
    fun go(state: NavState, dest: Dest): NavState =
        state.copy(dest = dest, detail = null, lastBackMs = 0L)

    /** 打开二级页；同类型重复打开只覆盖参数，不叠层。 */
    fun open(state: NavState, detail: Detail, taskId: String = "", expandLogs: Boolean = false): NavState =
        state.copy(detail = detail, submitTaskId = taskId, bindingExpandLogs = expandLogs, lastBackMs = 0L)

    /** 引导是二级页，不销毁主壳的 remember 状态（之前 MainActivity if/else 分支会重建整棵树）。 */
    fun setup(state: NavState, step: Int = 0): NavState =
        state.copy(detail = Detail.SETUP, setupStep = step.coerceIn(0, 3), lastBackMs = 0L)

    fun setupStep(state: NavState, step: Int): NavState =
        state.copy(setupStep = step.coerceIn(0, 3))

    /**
     * 系统返回键唯一入口。优先级：引导内回退 > 二级页回主壳 > 其他目的地回默认面板 > 面板双击退出。
     * 返回新状态与结果；调用方只在 Exit 时 finish()，其余绝不退出。
     */
    fun back(state: NavState, nowMs: Long): Pair<NavState, BackResult> {
        if (state.detail == Detail.SETUP && state.setupStep > 0) {
            return state.copy(setupStep = state.setupStep - 1, lastBackMs = 0L) to BackResult.Consumed
        }
        if (state.detail != null) {
            return state.copy(detail = null, lastBackMs = 0L) to BackResult.Consumed
        }
        if (state.dest != DEFAULT_DEST) {
            return state.copy(dest = DEFAULT_DEST, lastBackMs = 0L) to BackResult.Consumed
        }
        val first = state.lastBackMs == 0L || nowMs - state.lastBackMs >= DOUBLE_BACK_MS
        return if (first) {
            state.copy(lastBackMs = nowMs) to BackResult.Toast("再按一次返回键退出")
        } else {
            state.copy(lastBackMs = 0L) to BackResult.Exit
        }
    }

    /** 底栏是否可见：二级页一律隐藏，避免遮罩/页面/底栏三层叠一起。 */
    fun showBottomBar(state: NavState): Boolean = state.detail == null
}
