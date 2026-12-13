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
    fun offline(): String = "${DING}系统指令暂不可达。封禁维持，等待下一次同步。"
    fun statusUpdated(): String = "${DING}系统状态已更新。"
}
