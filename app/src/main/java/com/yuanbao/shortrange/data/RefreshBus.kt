package com.yuanbao.shortrange.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * UI 刷新总线（ADR-0027）：替代 6 个页面各自「每秒 poll++ 重组」的伪实时。
 * 只有真实事件才 bump：Worker 落库完成、Shizuku binder/授权回调、ON_RESUME。
 * 判据来自「假按钮审计」：状态必须由事件驱动，不能靠轮询假装实时。
 */
object RefreshBus {
    private val _tick = MutableStateFlow(0)
    val tick: StateFlow<Int> = _tick
    fun bump() { _tick.value = _tick.value + 1 }
}
