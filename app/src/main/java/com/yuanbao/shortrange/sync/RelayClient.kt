package com.yuanbao.shortrange.sync

import java.util.Base64
import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SnapshotJson
import com.yuanbao.shortrange.data.SyncStore
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 唯一网络出口：GET /repos/{owner}/{repo}/contents/state.json，带 If-None-Match。 */
class RelayClient(private val store: SyncStore) {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    sealed interface FetchResult {
        data class Changed(val snapshot: Snapshot, val etag: String, val rawJson: String) : FetchResult
        data object NotModified : FetchResult
        data class Failure(val code: Int, val resetAtSec: Long?, val retryAfterSec: Long?, val message: String) : FetchResult
    }

    fun fetch(owner: String, repo: String): FetchResult {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$owner/$repo/contents/state.json?ref=main")
            .header("Authorization", "Bearer ${store.token()}")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .apply { val e = store.etag(); if (e.isNotBlank()) header("If-None-Match", e) }
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    304 -> FetchResult.NotModified
                    200 -> {
                        val body = resp.body?.string().orEmpty()
                        val raw = decodeContent(body)
                        val snap = raw?.let { runCatching { SnapshotJson.decodeFromString<Snapshot>(it) }.getOrNull() }
                        if (raw == null || snap == null) FetchResult.Failure(200, null, null, "schema/invalid content")
                        else FetchResult.Changed(snap, resp.header("ETag").orEmpty(), raw)
                    }
                    else -> FetchResult.Failure(
                        resp.code,
                        resp.header("X-RateLimit-Reset")?.toLongOrNull(),
                        resp.header("Retry-After")?.toLongOrNull(),
                        resp.message
                    )
                }
            }
        } catch (e: Exception) {
            FetchResult.Failure(-1, null, null, e.message.orEmpty())
        }
    }

    /** v3 面板：用同一把只读令牌拉中转仓内任意 HTML 文件，私有仓不能走 raw.githubusercontent.com。 */
    fun fetchFile(path: String): FileResult {
        val req = Request.Builder()
            .url("https://api.github.com/repos/${SyncStore.RELAY_OWNER}/${SyncStore.RELAY_REPO}/contents/$path?ref=main")
            .header("Authorization", "Bearer " + store.token())
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 200) {
                    val raw = decodeContent(resp.body?.string().orEmpty())
                    if (raw == null) FileResult.Failure(200, "content decode failed")
                    else FileResult.Ok(raw)
                } else FileResult.Failure(resp.code, resp.message)
            }
        } catch (e: Exception) { FileResult.Failure(-1, e.message.orEmpty()) }
    }

    sealed interface FileResult {
        data class Ok(val text: String) : FileResult
        data class Failure(val code: Int, val message: String) : FileResult
    }

    /** contents API 默认返回 base64 的 content 字段；私有仓不能走 raw.githubusercontent.com。 */
    private fun decodeContent(body: String): String? = runCatching {
        val obj = SnapshotJson.decodeFromString<JsonObject>(body)
        val b64 = obj["content"]?.jsonPrimitive?.content ?: return null
        String(Base64.getMimeDecoder().decode(b64), Charsets.UTF_8)
    }.getOrNull()
}
