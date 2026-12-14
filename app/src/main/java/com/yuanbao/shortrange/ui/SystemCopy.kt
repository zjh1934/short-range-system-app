package com.yuanbao.shortrange.ui

import com.yuanbao.shortrange.data.TaskItem

/**
 * 系统台词库（纯函数、可 JVM 单测）：口吻规范见 docs/系统设定.md。
 * 「叮——」是系统流的听觉钩子；第二人称「宿主」；不解释技术实现。
 */
object SystemCopy {
    const val DING = "叮——"

    fun typeLabel(type: String): String = when (type) {
        "main" -> "主线"; "daily" -> "日常"; else -> "支线"
    }
    fun difficultyLabel(d: String): String = when (d) {
        "easy" -> "简单"; "medium" -> "普通"; "hard" -> "困难"; "legendary" -> "传说"; else -> d
    }

    /** 发布播报：优先用系统侧下发的 tts_line；缺失时按公告字段拼一条，绝不裸念标题。 */
    fun announce(task: TaskItem): String {
        if (task.ttsLine.isNotBlank()) return task.ttsLine
        val ev = task.evidence.joinToString("、").ifBlank { "指定证据" }
        val penalty = task.penalty?.text?.takeIf { it.isNotBlank() } ?: "任务失败，娱乐应用保持封禁。"
        return "$DING${typeLabel(task.type)}任务已发布：${task.title}。截止 ${task.deadline.ifBlank { "系统另行通知" }}，需要提交 $ev。$penalty"
    }

    fun approved(reason: String): String = "${DING}验收通过。系统已记录裁决：$reason"
    fun rejected(reason: String): String = "${DING}验收驳回。理由：$reason 请按指引重交，封禁维持。"
    fun rewarded(minutes: Int): String =
        if (minutes > 0) "${DING}限时解封已生效：${minutes} 分钟。到点自动回封。" else "${DING}奖励已签发，成长数值已更新。"
    fun offline(): String = "${DING}系统指令暂不可达。当前不会封禁任何应用，完成设置后才会生效。"
    fun statusUpdated(): String = "${DING}系统状态已更新。"

    /** 同步结果人话：不让宿主面对一个裸数字错误码。 */
    fun syncResult(code: Int, message: String = ""): String = when (code) {
        200 -> "已接收系统指令，面板与公告已更新。"
        304 -> "系统状态未变化，无需重复下发。"
        401 -> "令牌没有通过系统验证。重新填一次就好，其余不用动。"
        404 -> "系统没找到指令仓。多半是令牌没被授权读取，重新填一次。"
        403 -> "请求被拒绝：权限或配额不足，稍后会自动重试。"
        429 -> "请求过于频繁：已按系统时间退避。"
        -1 -> "网络不可达：检查网络后点「接收系统指令」重试。"
        0 -> "尚未接收过系统指令。填入令牌后点「接收系统指令」。"
        else -> "指令接收失败（$code）：" + message.ifBlank { "稍后自动重试" }
    }

    fun bound(mask: String): String = "${DING}系统终端绑定成功。令牌 $mask，正在接收系统指令。"
    fun unbound(): String = "${DING}绑定已解除。封禁同步解除，系统回到未激活态。"
    fun syncRequested(): String = "${DING}指令接收请求已提交，正在连接系统。"
    fun emptyToken(): String = "${DING}令牌为空，未绑定。请先填入只读令牌。"
    fun permissionOk(name: String): String = "${DING}已获取：$name。"

    /** ADR-0020 引导台词：每屏一句「你要做什么 + 为什么」，不出现工程术语。 */
    fun setupWelcome(): String = "叮——系统绑定开始。三步之后，任务公告会送到这块面板。系统只认证据，不认一句「完成了」。"
    fun setupWhyToken(): String = "这是一把只读钥匙：系统用它把任务公告送到你手机，不会读你的屏幕内容，也不会上传你的数据。只授权中转仓、只能读取。没有钥匙？向系统索取一把只读令牌。"
    fun setupWhyPermission(): String = "系统需要这四项权限才能替你管住娱乐软件。开启前会先告诉你为什么需要；暂不开启也能继续用，只是封禁不会生效。"
    fun setupDone(): String = "叮——系统终端已激活。主线任务即将下发。"
    fun tokenHint(): String = "重新填写令牌"
    fun retryHint(): String = "重试接收"
    fun continueSetup(): String = "继续设置"

    /** 错态 CTA 文案：按类型给可点的下一步，不甩裸码。 */
    fun syncAction(code: Int): String = when (code) {
        401, 404 -> tokenHint()
        -1, 403, 429 -> retryHint()
        else -> ""
    }
}
