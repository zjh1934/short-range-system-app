package com.yuanbao.shortrange.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 与私有仓 state.json v2 schema 对应；ignoreUnknownKeys 保证 v1 快照仍可解析、协议可继续扩字段。 */
val SnapshotJson = Json { ignoreUnknownKeys = true }

@Serializable
data class Snapshot(
    val version: Int,
    @SerialName("updated_at") val updatedAt: String = "",
    val system: SystemState? = null,
    @SerialName("lock_policy") val lockPolicy: LockPolicy = LockPolicy(),
    /** v3：系统之手（什么时候什么软件可用），默认值保证 v1/v2 快照仍可解析。 */
    val hand: HandState = HandState(),
    /** v3：系统下发的 HTML 面板；null 表示旧协议无面板。 */
    val panel: PanelSpec? = null,
    /** v3：整份快照封印；null 表示旧协议未封印（向后兼容，不强制验签）。 */
    val seal: Seal? = null,
    val tts: List<TtsItem> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val reviews: List<ReviewItem> = emptyList(),
    val unlocks: List<UnlockItem> = emptyList(),
    val revocations: List<Revocation> = emptyList()
)

/** v2 系统人格与宿主档案：面板把「变强」量化，这是系统流区别于普通打卡的关键。 */
@Serializable
data class SystemState(
    val persona: String = "neutral_executor",
    val voice: String = "",
    val host: HostState = HostState(),
    val broadcast: List<BroadcastItem> = emptyList()
)

@Serializable
data class HostState(
    val codename: String = "宿主",
    val level: Int = 1,
    val title: String = "未激活",
    val xp: Int = 0,
    @SerialName("xp_to_next") val xpToNext: Int = 100,
    val streak: Int = 0,
    @SerialName("approved_total") val approvedTotal: Int = 0
)

@Serializable data class BroadcastItem(val id: String, val text: String, val kind: String = "system")

/** v3 系统之手：未命中放行规则时按 default；规则命中则在时间窗内放行。 */
@Serializable data class HandState(val default: String = "allow", val rules: List<AccessRule> = emptyList())

@Serializable data class AccessRule(
    val id: String,
    val packages: List<String> = emptyList(),
    val from: String = "",
    val until: String = "",
    val reason: String = "",
    @SerialName("task_id") val taskId: String = "",
    /** ADR-0030：系统侧 manage_packages.py 下发的窗口契约，APP 用它编单调钟倒计时。 */
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("expire_at_wall") val expireAtWall: Long = 0L,
    @SerialName("risk_level") val riskLevel: String = ""
)

/** v3 HTML 面板指针：APP 只加载 sha256 匹配的 HTML。 */
@Serializable data class PanelSpec(val path: String = "", val version: Int = 0, val sha256: String = "")

/** v3 封印：对规范化串的 SHA-256 做 Ed25519 签名，防止写日志凭据改写权威快照。 */
@Serializable data class Seal(
    val algorithm: String = "",
    val canonicalization: String = "",
    @SerialName("payload_sha256") val payloadSha256: String = "",
    val sig: String = ""
)

@Serializable
data class LockPolicy(
    val mode: String = "block_all",
    val packages: List<String> = emptyList(),
    val whitelist: List<String> = emptyList()
)

@Serializable data class TtsItem(val id: String, val text: String, val queue: String = "flush")

/** v2 任务 = 系统公告：叙事、播报词、难度、类型、奖惩预告、XP。 */
@Serializable
data class TaskItem(
    val id: String,
    val title: String,
    val type: String = "side",
    val difficulty: String = "easy",
    val narrative: String = "",
    @SerialName("tts_line") val ttsLine: String = "",
    val tts: String = "",
    val deadline: String = "",
    val evidence: List<String> = emptyList(),
    val status: String = "issued",
    val penalty: Penalty? = null,
    val reward: Reward? = null,
    val xp: Int = 0,
    @SerialName("issued_at") val issuedAt: String = ""
)

@Serializable data class Penalty(val type: String = "keep_lock", val text: String = "")

@Serializable
data class Reward(
    val type: String = "unlock",
    val packages: List<String> = emptyList(),
    val minutes: Int = 0,
    val xp: Int = 0,
    val title: String = "",
    val text: String = ""
)

@Serializable
data class ReviewItem(
    @SerialName("task_id") val taskId: String,
    @SerialName("submission_id") val submissionId: String = "",
    val result: String,
    val reason: String,
    val version: Int = 0
)

@Serializable
data class UnlockItem(
    val id: String,
    @SerialName("task_id") val taskId: String,
    val packages: List<String> = emptyList(),
    val until: String,
    val nonce: String,
    val deviceHash: String = "",
    val sig: String = ""
)

@Serializable data class Revocation(val type: String = "unlock_id", val value: String = "")
