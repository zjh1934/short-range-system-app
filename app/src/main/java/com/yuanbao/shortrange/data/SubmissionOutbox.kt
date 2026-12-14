package com.yuanbao.shortrange.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.UUID

/**
 * 本地提交 outbox（ADR-0022）：路径含 submission_id，只新建不覆盖，天然幂等。
 * WorkManager 成功后才 ack；进程被杀/重启仍能从 SharedPreferences 续传。
 */
object SubmissionOutbox {
    @Serializable
    data class Entry(
        val submissionId: String,
        val taskId: String,
        val json: String,
        val createdAt: Long,
        /** 旧版单张截图名，保留只为兼容已在队列里的旧记录。 */
        val shotName: String = "",
        /** ADR-0033：一次提交可带多张截图，逐张上传、逐张可删。 */
        val shots: List<String> = emptyList()
    )

    private const val KEY = "submission_outbox"
    private const val KEY_DONE = "submission_done"

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("relay_submissions", Context.MODE_PRIVATE)

    fun pending(ctx: Context): List<Entry> = runCatching {
        SnapshotJson.decodeFromString<List<Entry>>(prefs(ctx).getString(KEY, "[]") ?: "[]")
    }.getOrDefault(emptyList())

    fun doneCount(ctx: Context): Int = prefs(ctx).getInt(KEY_DONE, 0)

    fun pendingFor(ctx: Context, taskId: String): Int = pending(ctx).count { it.taskId == taskId }

    /** 返回 submission_id，UI 立刻能显示「已进入提交队列」。 */
    fun enqueue(ctx: Context, taskId: String, json: String, shotName: String = ""): String {
        val id = "sub-" + UUID.randomUUID().toString().replace("-", "").take(12)
        val list = pending(ctx) + Entry(id, taskId, json, System.currentTimeMillis(), shotName)
        prefs(ctx).edit().putString(KEY, SnapshotJson.encodeToString(list)).apply()
        return id
    }

    /** 截图是在 enqueue 之后才落好正式名的，回填到同一条队列记录。 */
    fun attachShot(ctx: Context, id: String, shotName: String) = attachShots(ctx, id, listOf(shotName))

    /** 截图在 enqueue 之后才落好正式名，一次性回填同一条队列记录。 */
    fun attachShots(ctx: Context, id: String, names: List<String>) {
        val list = pending(ctx).map {
            if (it.submissionId == id) it.copy(shots = names, shotName = names.firstOrNull() ?: "")
            else it
        }
        prefs(ctx).edit().putString(KEY, SnapshotJson.encodeToString(list)).apply()
    }

    fun ack(ctx: Context, id: String) {
        val rest = pending(ctx).filterNot { it.submissionId == id }
        prefs(ctx).edit().putString(KEY, SnapshotJson.encodeToString(rest))
            .putInt(KEY_DONE, doneCount(ctx) + 1).apply()
    }
}
