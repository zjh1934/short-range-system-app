package com.yuanbao.shortrange.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 与私有仓 state.json v1 schema 一一对应；ignoreUnknownKeys 保证协议可向后兼容扩字段。 */
val SnapshotJson = Json { ignoreUnknownKeys = true }

@Serializable
data class Snapshot(
    val version: Int,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("lock_policy") val lockPolicy: LockPolicy = LockPolicy(),
    val tts: List<TtsItem> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val reviews: List<ReviewItem> = emptyList(),
    val unlocks: List<UnlockItem> = emptyList(),
    val revocations: List<Revocation> = emptyList()
)

@Serializable
data class LockPolicy(
    val mode: String = "block_all",
    val packages: List<String> = emptyList(),
    val whitelist: List<String> = emptyList()
)

@Serializable data class TtsItem(val id: String, val text: String, val queue: String = "flush")

@Serializable
data class TaskItem(
    val id: String,
    val title: String,
    val tts: String = "",
    val deadline: String = "",
    val evidence: List<String> = emptyList(),
    val status: String = "issued",
    val reward: Reward? = null,
    @SerialName("issued_at") val issuedAt: String = ""
)

@Serializable
data class Reward(val type: String = "unlock", val packages: List<String> = emptyList(), val minutes: Int = 0)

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
