package com.yuanbao.shortrange.data

import android.content.Context
import kotlinx.serialization.encodeToString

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

    /** Ed25519 验签通过后才会写入；验签接入前恒为空集 ⇒ 默认态是锁。 */
    fun verifiedUnlockIds(): Set<String> = p.getStringSet(KEY_VERIFIED, emptySet()) ?: emptySet()

    fun isVerified(id: String): Boolean = verifiedUnlockIds().contains(id)

    /** 已验签窗口：包名 → 到期毫秒（取同一包名下最晚的窗口）。 */
    fun unlockWindows(): Map<String, Long> = runCatching {
        SnapshotJson.decodeFromString<Map<String, Long>>(p.getString(KEY_WINDOWS, "{}") ?: "{}")
    }.getOrDefault(emptyMap())

    fun markVerified(id: String, nonce: String, untilMs: Long, packages: List<String> = emptyList()) {
        val ids = verifiedUnlockIds().toMutableSet(); ids.add(id)
        addNonce(nonce)
        val w = unlockWindows().toMutableMap()
        for (pkg in packages) w[pkg] = maxOf(w[pkg] ?: 0L, untilMs)
        p.edit().putStringSet(KEY_VERIFIED, ids)
            .putString(KEY_WINDOWS, SnapshotJson.encodeToString(w)).apply()
    }

    /** 清掉过期窗口，避免 Enforcer 拿到假窗口；墙钟回拨时不会清空（由单调水位兜底）。 */
    fun pruneWindows(nowWallMs: Long) {
        val w = unlockWindows().filterValues { it > nowWallMs }
        p.edit().putString(KEY_WINDOWS, SnapshotJson.encodeToString(w)).apply()
    }

    fun wipeVerified() = p.edit().remove(KEY_VERIFIED).remove(KEY_WINDOWS).apply()

    fun deviceHash(): String = p.getString(KEY_DEVICE_HASH, "") ?: ""
    fun saveDeviceHash(v: String) = p.edit().putString(KEY_DEVICE_HASH, v).apply()

    /** 系统公告播报去重：同一任务 id 只播报一次，避免每次 200 都念「叮」。 */
    fun announcedTaskIds(): Set<String> = p.getStringSet(KEY_ANNOUNCED_TASKS, emptySet()) ?: emptySet()
    fun markAnnounced(id: String) {
        val s = announcedTaskIds().toMutableSet(); s.add(id)
        p.edit().putStringSet(KEY_ANNOUNCED_TASKS, s).apply()
    }

    /** 裁决播报水位：只对新 version 的审核结论播报一次。 */
    fun lastAnnouncedReviewVersion(): Int = p.getInt(KEY_LAST_REVIEW_VERSION, 0)
    fun markAnnouncedReviewVersion(v: Int) = p.edit().putInt(KEY_LAST_REVIEW_VERSION, v).apply()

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
        private const val KEY_LAST_CODE = "last_code"; private const val KEY_WINDOWS = "unlock_windows"
        private const val KEY_DEVICE_HASH = "device_hash"
        private const val KEY_ANNOUNCED_TASKS = "announced_tasks"
        private const val KEY_LAST_REVIEW_VERSION = "last_review_version"
        const val RELAY_OWNER = "zjh1934"
        const val RELAY_REPO = "short-range-system-relay"
    }
}
