package com.yuanbao.shortrange.ui

import com.yuanbao.shortrange.data.Penalty
import com.yuanbao.shortrange.data.TaskItem
import org.junit.Assert.*
import org.junit.Test

/** 系统台词纯函数单测：口吻一致性是角色体验的可验收部分。 */
class SystemCopyTest {
    private fun task(line: String = "", type: String = "main", difficulty: String = "legendary") = TaskItem(
        id = "task-001", title = "系统绑定确认", type = type, difficulty = difficulty,
        ttsLine = line, deadline = "2026-12-15T23:59:00+08:00",
        evidence = listOf("screenshot", "text"), penalty = Penalty(text = "娱乐应用保持封禁。")
    )

    @Test fun `系统下发的播报词优先`() {
        val line = "叮——主线任务已发布：系统绑定确认。"
        assertEquals(line, SystemCopy.announce(task(line = line)))
    }
    @Test fun `缺播报词时拼出叮开头与公告要素`() {
        val s = SystemCopy.announce(task())
        assertTrue(s.startsWith(SystemCopy.DING))
        assertTrue(s.contains("主线任务已发布"))
        assertTrue(s.contains("系统绑定确认"))
        assertTrue(s.contains("screenshot"))
        assertTrue(s.contains("娱乐应用保持封禁"))
        assertFalse(s.contains("ETag"))
    }
    @Test fun `审核结论带叮与理由`() {
        assertTrue(SystemCopy.approved("证据齐全").contains("证据齐全"))
        assertTrue(SystemCopy.rejected("照片无关").contains("照片无关"))
        assertTrue(SystemCopy.rejected("照片无关").startsWith(SystemCopy.DING))
    }
    @Test fun `奖励与离线文案`() {
        assertTrue(SystemCopy.rewarded(30).contains("30 分钟"))
        assertTrue(SystemCopy.offline().startsWith(SystemCopy.DING))
        assertTrue(SystemCopy.statusUpdated().startsWith(SystemCopy.DING))
    }
    @Test fun `类型与难度标签`() {
        assertEquals("主线", SystemCopy.typeLabel("main"))
        assertEquals("日常", SystemCopy.typeLabel("daily"))
        assertEquals("支线", SystemCopy.typeLabel("side"))
        assertEquals("传说", SystemCopy.difficultyLabel("legendary"))
    }
}
