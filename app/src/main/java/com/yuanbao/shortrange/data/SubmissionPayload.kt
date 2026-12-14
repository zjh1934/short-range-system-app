package com.yuanbao.shortrange.data

/**
 * 验收载荷（纯 Kotlin、JVM 单测）：text 是宿主写的具体材料，screenshot 是本机落盘的截图名，
 * usage 是 UsageStatsManager 的真实统计。三者都只是「证据」，审核由系统侧做。
 */
object SubmissionPayload {
    fun esc(s: String): String = s
        .replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")

    fun build(
        submissionId: String,
        taskId: String,
        text: String,
        permissionFlags: Map<String, Boolean>,
        stateVersion: Int,
        elapsedMs: Long,
        device: String,
        submittedAt: String,
        client: String,
        shotName: String = "",
        shots: List<String> = emptyList(),
        usage: UsageEvidence.Report? = null
    ): String {
        val flags = permissionFlags.entries.joinToString(",") { (k, v) ->
            "\"" + esc(k) + "\":" + if (v) "true" else "false"
        }
        val usageJson = if (usage == null) "null" else
            "{\"day_start\":" + usage.dayStartMs + ",\"now\":" + usage.nowMs +
                ",\"elapsed\":" + usage.elapsedMs + ",\"available\":" + usage.available +
                ",\"total_foreground_ms\":" + usage.totalForegroundMs +
                ",\"apps\":[" + usage.apps.take(20).joinToString(",") { a ->
                    "{\"pkg\":\"" + esc(a.packageName) + "\",\"fg_ms\":" + a.foregroundMs + "}"
                } + "]}"
        val allShots = (shots + listOfNotNull(shotName.takeIf { it.isNotBlank() })).distinct()
        val primary = allShots.firstOrNull() ?: ""
        val sb = StringBuilder()
        sb.append("{\"submission_id\":\"").append(esc(submissionId))
            .append("\",\"task_id\":\"").append(esc(taskId))
            .append("\",\"kind\":\"").append(if (primary.isBlank()) "text" else "text+screenshot")
            .append("\",\"text\":\"").append(esc(text))
            .append("\",\"evidence_files\":[")
        sb.append(allShots.joinToString(",") { n ->
            "{\"file\":\"" + esc(n) + "\",\"type\":\"screenshot\"}"
        })
        sb.append("],\"attached\":{\"permissions\":{").append(flags)
            .append("},\"state_version\":").append(stateVersion)
            .append(",\"elapsed_ms\":").append(elapsedMs)
            .append(",\"device\":\"").append(esc(device)).append("\"")
            .append(",\"usage\":").append(usageJson).append("}")
            .append(",\"submitted_at\":\"").append(esc(submittedAt))
            .append("\",\"client\":\"").append(esc(client)).append("\"}")
        return sb.toString()
    }
}
