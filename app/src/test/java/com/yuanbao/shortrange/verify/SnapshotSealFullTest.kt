package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.*
import org.junit.Assert.*
import org.junit.Test

/**
 * 全字段合成向量：验证 Kotlin `SnapshotSeal.canonical()` 与中转仓 `tools/sign_state.py` 的
 * leaves() 在「有任务/规则/裁决/解封/播报/档案数值」时顺序仍完全一致，防止真机验签静默失败。
 * 不写入私密仓真实数据。
 */
class SnapshotSealFullTest {
    private val expected = "cf0160d02695450eb0347501f11f7e839ac8d06ee151f710d9c1adcad8566dab"
    private val sig = "iRS1Q6jeVhEHUdswghTNt/Itf6jeO/MprUKc7/57Bm1MURTtx3q6WyNN8OPR240PTJrifyjrWLzSJ+pREvPvBA=="

    private fun snap() = Snapshot(
        version = 9, updatedAt = "2026-12-14T12:00:00+08:00",
        system = SystemState("cold_ai", "v",
            HostState("宿主", 3, "践行者", 240, 300, 5, 7),
            listOf(BroadcastItem("bc-2", "叮——验收通过", "review"))),
        lockPolicy = LockPolicy("block_all", listOf("com.b", "com.a"), listOf("com.android.settings")),
        hand = HandState("block", listOf(AccessRule("rule-2", listOf("com.b"),
            "2026-12-14T20:00:00Z", "2026-12-14T22:00:00Z", "通过"))),
        panel = PanelSpec("panel/index.html", 2, "abc"),
        seal = null,
        tts = listOf(TtsItem("tts-9", "叮——任务已发布", "flush")),
        tasks = listOf(TaskItem("task-9", "阅读", "daily", "hard", "宿主，请阅读。",
            "叮——日常任务已发布", "", "2026-12-15T22:00:00+08:00", listOf("text", "photo"),
            "issued", Penalty("keep_lock", "保持封禁"),
            Reward("composite", listOf("com.a"), 30, 40, "读者", "解封30分钟"), 40,
            "2026-12-14T08:00:00+08:00")),
        reviews = listOf(ReviewItem("task-8", "sub-8", "rejected", "材料不足", 8)),
        unlocks = listOf(UnlockItem("u-1", "task-7", listOf("com.a"),
            "2026-12-14T21:30:00+08:00", "n1", "", "sig1")),
        revocations = listOf(Revocation("unlock_id", "u-0"))
    )

    @Test fun `全字段规范化串与签名工具一致`() = assertEquals(expected, SnapshotSeal.digestHex(snap()))

    @Test fun `全字段带封印验签通过`() =
        assertTrue(SnapshotSeal.verify(snap().copy(seal = Seal("ed25519", "len-prefixed-v3", expected, sig))))

    @Test fun `改动广播文案即失效`() {
        val s = snap().copy(system = snap().system!!.copy(broadcast = listOf(BroadcastItem("bc-2", "改动", "review"))))
        assertFalse(SnapshotSeal.verify(s.copy(seal = Seal("ed25519", "len-prefixed-v3", expected, sig))))
    }
}
