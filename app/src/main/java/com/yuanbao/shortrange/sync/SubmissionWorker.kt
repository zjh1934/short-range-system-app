package com.yuanbao.shortrange.sync

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuanbao.shortrange.data.EvidenceStore
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SubmissionOutbox
import com.yuanbao.shortrange.data.SubmissionPayload
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UsageEvidence
import com.yuanbao.shortrange.ui.readPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * 原生提交通道（ADR-0022 / 0024）：文字载荷 + 可选截图，一起写进中转仓 submissions/。
 * 用第二把只写 PAT；每个 submission 一个独立文件，GET 200 视为已提交（幂等），
 * 404 才 PUT 创建。截图另起一个 base64 文件，失败不影响文字结论的提交。
 */
class SubmissionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
    private val base = "https://api.github.com/repos/${SyncStore.RELAY_OWNER}/${SyncStore.RELAY_REPO}/contents/"

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        val store = SyncStore(c)
        val queue = SubmissionOutbox.pending(c)
        if (queue.isEmpty()) return@withContext Result.success()
        val token = store.logToken()
        if (token.isBlank()) {
            LogBook.append(c, "submission", detail = "提交令牌未配置，材料留在本地队列", code = 0)
            return@withContext Result.retry()
        }
        var allOk = true
        for (e in queue) {
            val path = "submissions/" + e.taskId + "-" + e.submissionId + ".json"
            val exists = head(path, token)
            if (exists == 200) {
                SubmissionOutbox.ack(c, e.submissionId)
                shotNames(e).forEach { EvidenceStore.cleanup(c, it) }
                LogBook.append(c, "submission", detail = "幂等确认：" + e.submissionId, code = 200)
                continue
            }
            if (exists != 404) { allOk = false; continue }
            val now = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(System.currentTimeMillis()).atOffset(ZoneOffset.UTC))
            val perms = readPermissions(c)
            val usage = UsageEvidence.today(c)
            val json = SubmissionPayload.build(
                submissionId = e.submissionId, taskId = e.taskId, text = e.json,
                permissionFlags = mapOf("accessibility" to perms.accessibility, "overlay" to perms.overlay,
                    "usage" to perms.usage, "notifications" to perms.notifications),
                stateVersion = store.version(), elapsedMs = SystemClock.elapsedRealtime(),
                device = store.deviceHash().take(8), submittedAt = now,
                client = "com.yuanbao.shortrange", shots = shotNames(e),
                usage = if (perms.usage) usage else null
            )
            val code = put(path, token, "submission: " + e.taskId + "/" + e.submissionId, json)
            if (code in 200..299) {
                // 截图单独一个文件：与文字载荷同目录、同前缀，审核时可逐条对照
                // ADR-0033：多张截图逐张独立文件，文件名与 evidence_files 一一对应
                shotNames(e).forEach { name ->
                    val shot = EvidenceStore.file(c, name)
                    if (shot.exists()) {
                        val shotPath = "submissions/" + name
                        val b64 = Base64.getEncoder().encodeToString(shot.readBytes())
                        val sc = put(shotPath, token, "evidence: " + e.submissionId, b64, rawBase64 = true)
                        LogBook.append(c, "submission_shot", detail = "截图上传 " + name + " " + sc, code = sc)
                    }
                }
                SubmissionOutbox.ack(c, e.submissionId)
                shotNames(e).forEach { EvidenceStore.cleanup(c, it) }
                LogBook.append(c, "submission", detail = "已提交 " + e.taskId + "/" + e.submissionId
                    + "（含真实用量统计 " + UsageEvidence.human(usage.totalForegroundMs) + "）", code = code)
            } else {
                allOk = false
                LogBook.append(c, "submission", detail = "提交失败，稍后重试", code = code)
            }
        }
        com.yuanbao.shortrange.data.RefreshBus.bump()
        if (allOk) Result.success() else Result.retry()
    }

    /** 兼容旧队列的单张字段；新提交一律走 shots 列表。 */
    private fun shotNames(e: SubmissionOutbox.Entry): List<String> =
        if (e.shots.isNotEmpty()) e.shots
        else listOfNotNull(e.shotName.takeIf { it.isNotBlank() })

    private fun head(path: String, token: String): Int {
        val req = Request.Builder().url(base + path + "?ref=main")
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json").build()
        return runCatching { client.newCall(req).execute().use { it.code } }.getOrDefault(-1)
    }

    /** rawBase64=true 表示 body 已是 base64（截图），不再二次编码。 */
    private fun put(path: String, token: String, message: String, body: String,
                    rawBase64: Boolean = false): Int {
        val content = if (rawBase64) body
            else Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8))
        val obj = "{\"message\":\"" + message + "\",\"content\":\"" + content + "\",\"branch\":\"main\"}"
        val req = Request.Builder().url(base + path)
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json")
            .put(obj.toRequestBody("application/json".toMediaType())).build()
        return runCatching { client.newCall(req).execute().use { it.code } }.getOrDefault(-1)
    }

    companion object {
        const val UNIQUE = "relay-submission"
        fun enqueue(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<SubmissionWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.KEEP, req)
        }
    }
}
