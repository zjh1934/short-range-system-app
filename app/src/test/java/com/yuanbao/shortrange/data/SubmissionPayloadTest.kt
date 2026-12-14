package com.yuanbao.shortrange.data

import org.junit.Assert.*
import org.junit.Test

class SubmissionPayloadTest {
    private val flags = mapOf("accessibility" to true, "overlay" to true,
        "usage" to true, "notifications" to false)

    private fun build() = SubmissionPayload.build(
        submissionId = "sub-abc123", taskId = "task-001",
        text = "已开启无障碍、悬浮窗、用量权限，并填入只读令牌",
        permissionFlags = flags, stateVersion = 4, elapsedMs = 1234567L,
        device = "abcdef12", submittedAt = "2026-12-14T04:00:00Z",
        client = "com.yuanbao.shortrange")

    @Test fun `载荷含任务号与提交号`() {
        val j = build()
        assertTrue(j.contains("\"submission_id\":\"sub-abc123\""))
        assertTrue(j.contains("\"task_id\":\"task-001\""))
        assertTrue(j.contains("\"kind\":\"text\""))
    }

    @Test fun `机器附证四项权限与单调时钟都在`() {
        val j = build()
        assertTrue(j.contains("\"accessibility\":true"))
        assertTrue(j.contains("\"notifications\":false"))
        assertTrue(j.contains("\"state_version\":4"))
        assertTrue(j.contains("\"elapsed_ms\":1234567"))
        assertTrue(j.contains("\"device\":\"abcdef12\""))
    }

    @Test fun `文本转义不破坏 JSON 结构`() {
        val j = SubmissionPayload.build("sub-1", "task-1", "第一行\n第二行 \"引号\" \\反斜杠",
            flags, 4, 1L, "dev", "t", "c")
        assertTrue(j.contains("\\n"))
        assertTrue(j.contains("\\\"引号\\\""))
        assertTrue(j.contains("\\\\反斜杠"))
        assertEquals(3, j.count { it == '{' })  // 根 + attached + permissions，转义不引入额外花括号
    }

    @Test fun `载荷不携带令牌或私钥`() {
        val j = build()
        assertFalse(j.contains("ghp_"))
        assertFalse(j.contains("github_pat_"))
        assertFalse(j.contains("PRIVATE KEY"))
    }
}
