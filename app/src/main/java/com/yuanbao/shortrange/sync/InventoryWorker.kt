package com.yuanbao.shortrange.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuanbao.shortrange.apps.InstalledApps
import com.yuanbao.shortrange.data.InventoryPayload
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UsageEvidence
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
 * 应用清单回传到中转仓（ADR-0025）：APP 自动上传 inventory/{device}.json，
 * 系统侧在沙盒读它、自己定管控策略、写 state.json 下发。宿主不勾选、不决定。
 * 与第二把只写令牌同通道；每次覆盖同一文件（带 sha），幂等、不留历史。
 */
class InventoryWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val client = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).build()
    private val base = "https://api.github.com/repos/${SyncStore.RELAY_OWNER}/${SyncStore.RELAY_REPO}/contents/"

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        val store = SyncStore(c)
        val token = store.logToken()
        if (token.isBlank()) return@withContext Result.success()   // 没配日志令牌就先不回传，不反复重试
        val apps = InstalledApps.launcherApps(c)
        val usage = UsageEvidence.today(c)
        val now = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(System.currentTimeMillis()).atOffset(ZoneOffset.UTC))
        val device = LogBook.device(c)
        val json = InventoryPayload.build(device, now, store.version(),
            apps.map { InventoryPayload.from(it, usage.of(it.packageName)) })
        val path = "inventory/" + device + ".json"
        val head = Request.Builder().url(base + path + "?ref=main")
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json").build()
        val (code, body) = runCatching {
            client.newCall(head).execute().use { it.code to (it.body?.string().orEmpty()) }
        }.getOrDefault(-1 to "")
        if (code != 200 && code != 404) return@withContext Result.retry()
        val sha = if (code == 200) runCatching {
            org.json.JSONObject(body).getString("sha")
        }.getOrNull() else null
        val put = "{\"message\":\"inventory: " + device + " (" + apps.size + ")\"," +
            "\"content\":\"" + Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8)) +
            "\",\"branch\":\"main\"" + (if (sha != null) ",\"sha\":\"" + sha + "\"" else "") + "}"
        val req = Request.Builder().url(base + path)
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json")
            .put(put.toRequestBody("application/json".toMediaType())).build()
        val result = runCatching { client.newCall(req).execute().use { it.code } }.getOrDefault(-1)
        if (result in 200..299) {
            LogBook.append(c, "inventory", detail = "已回传 " + apps.size + " 个应用（含图标）", code = result)
            store.markInventory(result, apps.size)
            com.yuanbao.shortrange.data.RefreshBus.bump()
            Result.success()
        } else {
            LogBook.append(c, "inventory", detail = "清单回传失败，稍后重试", code = result)
            store.markInventory(result, 0)
            com.yuanbao.shortrange.data.RefreshBus.bump()
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE = "relay-inventory"
        fun enqueue(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<InventoryWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.KEEP, req)
        }
    }
}
