package com.yuanbao.shortrange.data

import android.content.Context

/**
 * 本地权威缓存：ETag / version / 快照 / nonce 去重 / 单调时钟水位。
 * 阶段 1 用 SharedPreferences 同步读写，WorkManager 里直接调用最稳；
 * Room outbox 留到阶段 3（见 ADR-0009）。
 */
class SyncStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("relay_sync", Context.MODE_PRIVATE)

    fun etag(): String = p.getString(KEY_ETAG, "") ?: ""
    fun version(): Int = p.getInt(KEY_VERSION, 0)
    fun snapshot(): Snapshot? = p.getString(KEY_SNAPSHOT, null)?.let {
        runCatching { SnapshotJson.decodeFromString<Snapshot>(it) }.getOrNull()
    }
    fun save(etag: String, version: Int, rawJson: String) {
        p.edit().putString(KEY_ETAG, etag).putInt(KEY_VERSION, version).putString(KEY_SNAPSHOT, rawJson).apply()
    }

    fun token(): String = p.getString(KEY_TOKEN, "") ?: ""
    fun saveToken(value: String) = p.edit().putString(KEY_TOKEN, value).apply()

    fun seenNonce(nonce: String): Boolean = (p.getStringSet(KEY_NONCES, emptySet()) ?: emptySet()).contains(nonce)
    fun addNonce(nonce: String) {
        val s = (p.getStringSet(KEY_NONCES, emptySet()) ?: emptySet()).toMutableSet()
        s.add(nonce)
        p.edit().putStringSet(KEY_NONCES, s).apply()
    }

    /** 阶段 3 验签通过后才会写入；阶段 1 恒为空集 ⇒ 默认态是锁。 */
    fun verifiedUnlockIds(): Set<String> = p.getStringSet(KEY_VERIFIED, emptySet()) ?: emptySet()

    fun monotonicWatermark(): Long = p.getLong(KEY_WATERMARK, 0L)
    fun bumpWatermark(nowElapsed: Long) {
        if (nowElapsed > monotonicWatermark()) p.edit().putLong(KEY_WATERMARK, nowElapsed).apply()
    }

    fun markSync(code: Int) = p.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).putInt(KEY_LAST_CODE, code).apply()
    fun lastSyncAt(): Long = p.getLong(KEY_LAST_SYNC, 0L)
    fun lastSyncCode(): Int = p.getInt(KEY_LAST_CODE, 0)

    companion object {
        private const val KEY_ETAG = "etag"; private const val KEY_VERSION = "version"
        private const val KEY_SNAPSHOT = "snapshot"; private const val KEY_TOKEN = "pat"
        private const val KEY_NONCES = "nonces"; private const val KEY_VERIFIED = "verified_unlocks"
        private const val KEY_WATERMARK = "watermark"; private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LAST_CODE = "last_code"
        const val RELAY_OWNER = "zjh1934"
        const val RELAY_REPO = "short-range-system-relay"
    }
}
