package com.yuanbao.shortrange.engine

/**
 * 激活闸门（ADR-0016）：把「默认态是锁」限定在 ACTIVE 之后。
 * 纯函数、不碰 Android 对象，可 JVM 单测；真机误拦的根因就靠它收口。
 */
enum class Activation { NOT_BOUND, NO_POLICY, ACTIVE }

object ActivationGate {
    /** 令牌缺失 ⇒ 未绑定；有令牌但受管名单为空 ⇒ 未配置名单；两者齐备 ⇒ 已激活。 */
    fun of(tokenPresent: Boolean, managedPackages: List<String>): Activation = when {
        !tokenPresent -> Activation.NOT_BOUND
        managedPackages.isEmpty() -> Activation.NO_POLICY
        else -> Activation.ACTIVE
    }

    fun label(a: Activation): String = when (a) {
        Activation.NOT_BOUND -> "未绑定"
        Activation.NO_POLICY -> "待确认名单"
        Activation.ACTIVE -> "已激活"
    }

    /** 宿主可见的下一步指引，不出现工程术语。 */
    fun hint(a: Activation): String = when (a) {
        Activation.NOT_BOUND -> "系统终端尚未绑定。先填入只读令牌，系统才会把任务公告下发到这块面板。"
        Activation.NO_POLICY -> "系统已连上，受管名单由系统分析应用清单后下发。名单下发前不会封禁任何应用。"
        Activation.ACTIVE -> "系统执行中。封禁只在已确认的受管应用上生效。"
    }
}
