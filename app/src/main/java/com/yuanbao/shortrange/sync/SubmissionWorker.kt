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
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SubmissionOutbox
import com.yuanbao.shortrange.data.SubmissionPayload
import com.yuanbao.shortrange.data.SyncStore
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
 * 原生提交通道（ADR-0022 / 通道 B）：把验收材料写进中转仓 submissions/。
 * 用第二把只写 PAT；每个 submission 一个独立文件，GET 200 即视为已提交（幂等），
 * 404 才 PUT 创建。GitHub Contents API 要求 base64 content + branch，创建不需要 sha。
 */
class SubmissionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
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
            val head = Request.Builder().url(base + path + "?ref=main")
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/vnd.github+json").build()
            val exists = runCatching { client.newCall(head).execute().use { it.code } }.getOrDefault(-1)
            if (exists == 200) {          // 已提交成功（可能是上次 ack 前进程被杀）
                SubmissionOutbox.ack(c, e.submissionId)
                LogBook.append(c, "submission", detail = "幂等确认：" + e.submissionId, code = 200)
                continue
            }
            if (exists != 404) { allOk = false; continue }
            val now = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(System.currentTimeMillis()).atOffset(ZoneOffset.UTC))
            val perms = readPermissions(c)
            val json = SubmissionPayload.build(
                submissionId = e.submissionId, taskId = e.taskId,
                text = e.json,                  // outbox 里存的是宿主写的证据正文
                permissionFlags = mapOf("accessibility" to perms.accessibility, "overlay" to perms.overlay,
                    "usage" to perms.usage, "notifications" to perms.notifications),
                stateVersion = store.version(), elapsedMs = SystemClock.elapsedRealtime(),
                device = store.deviceHash().take(8), submittedAt = now,
                client = "com.yuanbao.shortrange"
            )
            val body = "{\"message\":\"submission: " + e.taskId + "/" + e.submissionId +
                "\",\"content\":\"" + Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8)) +
                "\",\"branch\":\"main\"}"
            val req = Request.Builder().url(base + path)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/vnd.github+json")
                .put(body.toRequestBody("application/json".toMediaType())).build()
            val code = runCatching { client.newCall(req).execute().use { it.code } }.getOrDefault(-1)
            if (code in 200..299) {
                SubmissionOutbox.ack(c, e.submissionId)
                LogBook.append(c, "submission", detail = "已提交 " + e.taskId + "/" + e.submissionId, code = code)
            } else {
                allOk = false
                LogBook.append(c, "submission", detail = "提交失败，稍后重试", code = code)
            }
        }
        if (allOk) Result.success() else Result.retry()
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
