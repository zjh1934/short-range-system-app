package com.yuanbao.shortrange.data

/**
 * 验收材料载荷（纯 Kotlin、可 JVM 单测）：不依赖 Android / org.json，避免本地单测拿到 stub。
 * 系统只认证据：text 是宿主写的具体材料，attached 是终端自动附上的机器附证，不能替代证据。
 */
object SubmissionPayload {
    fun esc(s: String): String = s
        .replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")

    /** 与中转仓 submissions/README.md 的单文件格式一致。 */
    fun build(
        submissionId: String,
        taskId: String,
        text: String,
        permissionFlags: Map<String, Boolean>,
        stateVersion: Int,
        elapsedMs: Long,
        device: String,
        submittedAt: String,
        client: String
    ): String {
        val flags = permissionFlags.entries.joinToString(",") { (k, v) ->
            "\"" + esc(k) + "\":" + if (v) "true" else "false"
        }
        return "{\"submission_id\":\"" + esc(submissionId) +
            "\",\"task_id\":\"" + esc(taskId) +
            "\",\"kind\":\"text\",\"text\":\"" + esc(text) +
            "\",\"attached\":{\"permissions\":{" + flags +
            "},\"state_version\":" + stateVersion +
            ",\"elapsed_ms\":" + elapsedMs +
            ",\"device\":\"" + esc(device) + "\"}" +
            ",\"submitted_at\":\"" + esc(submittedAt) +
            "\",\"client\":\"" + esc(client) + "\"}"
    }
}
