package com.yuanbao.shortrange.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * 详细日志上传（ADR-0018）：本地队列 → PUT contents API 到 logs/{device}/{date}.jsonl。
 * 用第二把只写令牌；带 blob sha 更新，409 重取 sha 重试一次；成功才清已上传段。
 */
class LogUploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val base = "https://api.github.com/repos/${SyncStore.RELAY_OWNER}/${SyncStore.RELAY_REPO}/contents/"

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        val store = SyncStore(c)
        val lines = LogBook.pending(c)
        if (lines.isEmpty()) return@withContext Result.success()
        val token = store.logToken()
        if (token.isBlank()) {
            LogBook.append(c, "log_upload", detail = "日志令牌未配置，仅本地记录", code = 0)
            return@withContext Result.success()
        }
        val date = LocalDate.now(ZoneOffset.UTC).toString()
        val path = "logs/" + LogBook.device(c) + "/" + date + ".jsonl"
        fun get(path: String): Pair<Int, String> {
            val req = Request.Builder().url(base + path + "?ref=main")
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/vnd.github+json").build()
            return runCatching {
                client.newCall(req).execute().use { r -> r.code to (r.body?.string().orEmpty()) }
            }.getOrDefault(-1 to "")
        }
        fun put(path: String, sha: String?, body: String): Int {
            val obj = JSONObject().put("message", "log: " + path)
                .put("content", Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8)))
                .put("branch", "main")
            if (sha != null) obj.put("sha", sha)
            val req = Request.Builder().url(base + path)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/vnd.github+json")
                .put(obj.toString().toRequestBody("application/json".toMediaType())).build()
            return runCatching { client.newCall(req).execute().use { it.code } }.getOrDefault(-1)
        }
        var (code, body) = get(path)
        var sha: String? = null
        if (code == 200) {
            sha = runCatching { JSONObject(body).getString("sha") }.getOrNull()
            body = runCatching {
                String(Base64.getMimeDecoder().decode(JSONObject(body).getString("content")), Charsets.UTF_8)
            }.getOrDefault("")
        } else if (code != 404) {
            LogBook.append(c, "log_upload", detail = "读取日志文件失败", code = code)
            return@withContext Result.retry()
        }
        val merged = (if (body.isBlank()) "" else body.trimEnd('\n') + "\n") + lines.joinToString("\n") + "\n"
        var result = put(path, sha, merged)
        if (result == 409 || result == 422) {          // 并发导致 sha 过期，重取一次
            val g = get(path)
            if (g.first == 200) {
                val s2 = runCatching { JSONObject(g.second).getString("sha") }.getOrNull()
                result = put(path, s2, merged)
            }
        }
        if (result in 200..299) {
            LogBook.ack(c, lines.size)
            store.markLogUploadAt()
            LogBook.append(c, "log_upload", detail = "已上传 " + lines.size + " 条", code = result)
            com.yuanbao.shortrange.data.RefreshBus.bump()
            Result.success()
        } else {
            LogBook.append(c, "log_upload", detail = "上传失败，稍后重试", code = result)
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE = "relay-log-upload"
        const val PERIODIC = "relay-log-periodic"
        /** ADR-0033：详细日志定时上传（默认 30 分钟一次，设置页可关）。 */
        fun schedule(ctx: Context) {
            if (!SyncStore(ctx).autoLogUpload()) return
            val req = PeriodicWorkRequestBuilder<LogUploadWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP, req)
        }
        fun cancelPeriodic(ctx: Context) =
            WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
        /** 手动上传用 REPLACE，连续点也能立刻再跑一次；定时任务仍走 KEEP。 */
        fun enqueue(ctx: Context, manual: Boolean = false) {
            val req = OneTimeWorkRequestBuilder<LogUploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(UNIQUE,
                if (manual) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req)
        }
    }
}
