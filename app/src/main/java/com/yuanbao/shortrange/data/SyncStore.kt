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

    // ADR-0027：快照解析结果内存缓存（同一进程内多页面共享），key 是 raw JSON 的身份，
    // 避免「UI 刷新 → 多处重复 decodeFromString 大 JSON」。
    @Volatile private var cachedRaw: String? = null
    @Volatile private var cachedSnapshot: Snapshot? = null

    fun etag(): String = p.getString(KEY_ETAG, "") ?: ""
    fun version(): Int = p.getInt(KEY_VERSION, 0)
    fun snapshot(): Snapshot? {
        val raw = p.getString(KEY_SNAPSHOT, null) ?: return null
        if (raw === cachedRaw) return cachedSnapshot
        val parsed = runCatching { SnapshotJson.decodeFromString<Snapshot>(raw) }.getOrNull()
        cachedRaw = raw; cachedSnapshot = parsed
        return parsed
    }
    fun save(etag: String, version: Int, rawJson: String) {
        val known = runCatching {
            SnapshotJson.decodeFromString<Snapshot>(rawJson).lockPolicy.packages
        }.getOrDefault(emptyList())
        p.edit().putString(KEY_ETAG, etag).putInt(KEY_VERSION, version)
            .putString(KEY_SNAPSHOT, rawJson)
            .putStringSet(KEY_KNOWN_MANAGED, known.toSet()).apply()
    }

    /** 令牌密文存本地，读取时由 AndroidKeystore 解密；RelayClient 是唯一出口。 */
    fun token(): String = runCatching { TokenVault.decrypt(p.getString(KEY_TOKEN, "") ?: "") }.getOrDefault("")
    fun saveToken(value: String) = p.edit()
        .putString(KEY_TOKEN, runCatching { TokenVault.encrypt(value.trim()) }.getOrDefault("")).apply()
    fun hasToken(): Boolean = !p.getString(KEY_TOKEN, "").isNullOrBlank()

    /** 第二把钥匙：仅授权中转仓、Contents: write，只用于 logs/ 上传（ADR-0018）。 */
    fun logToken(): String = runCatching { TokenVault.decrypt(p.getString(KEY_LOG_TOKEN, "") ?: "") }.getOrDefault("")
    fun saveLogToken(value: String) = p.edit()
        .putString(KEY_LOG_TOKEN, runCatching { TokenVault.encrypt(value.trim()) }.getOrDefault("")).apply()
    fun hasLogToken(): Boolean = !p.getString(KEY_LOG_TOKEN, "").isNullOrBlank()
    fun logTokenMasked(): String = if (!hasLogToken()) "未配置" else TokenVault.mask(logToken())

    /** ADR-0020：首次引导进度与完成标记。跳过只收起引导，不拦功能。 */
    fun setupDone(): Boolean = p.getBoolean(KEY_SETUP_DONE, false)
    fun markSetupDone() = p.edit().putBoolean(KEY_SETUP_DONE, true).apply()
    fun setupStep(): Int = p.getInt(KEY_SETUP_STEP, 0).coerceIn(0, 3)
    fun saveSetupStep(step: Int) = p.edit().putInt(KEY_SETUP_STEP, step.coerceIn(0, 3)).apply()
    fun setupSkipped(): Boolean = p.getBoolean(KEY_SETUP_SKIPPED, false)
    fun markSetupSkipped() = p.edit().putBoolean(KEY_SETUP_SKIPPED, true).apply()
    fun clearSetupSkipped() = p.edit().remove(KEY_SETUP_SKIPPED).apply()

    /** 已验签通过的 HTML 面板缓存（离线也能显示面板）。 */
    fun panelHtml(): String = p.getString(KEY_PANEL_HTML, "") ?: ""
    fun savePanelHtml(html: String, version: Int) = p.edit()
        .putString(KEY_PANEL_HTML, html).putInt(KEY_PANEL_VERSION, version).apply()
    fun panelVersion(): Int = p.getInt(KEY_PANEL_VERSION, 0)

    fun tokenMasked(): String = if (!hasToken()) "未绑定" else TokenVault.mask(token())

    /** ADR-0016：最后已知受管名单，供已激活态离线回落使用。 */
    fun lastKnownManaged(): Set<String> = p.getStringSet(KEY_KNOWN_MANAGED, emptySet()) ?: emptySet()
    /** ADR-0025：系统下发名单的本地镜像（SyncWorker 验签后写入），宿主不勾选、不决定。 */
    fun managedPackages(): Set<String> = p.getStringSet(KEY_MANAGED, emptySet()) ?: emptySet()
    fun saveManagedPackages(pkgs: Set<String>) = p.edit()
        .putStringSet(KEY_MANAGED, pkgs)
        .putStringSet(KEY_KNOWN_MANAGED, pkgs).apply()
    fun hasManagedList(): Boolean = managedPackages().isNotEmpty()

    fun activation(): com.yuanbao.shortrange.engine.Activation =
        com.yuanbao.shortrange.engine.ActivationGate.of(hasToken(), managedPackages().toList())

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

    // ===== ADR-0029 奖励密钥（对话窗口发奖，APP 离线兑换）=====
    /** 已消费的密钥 nonce：一把只能用一次，本地持久化，重装前一直有效。 */
    fun redeemedNonces(): Set<String> = p.getStringSet(KEY_REDEEMED_NONCES, emptySet()) ?: emptySet()

    /**
     * 兑换落库：把密钥携带的「包名 + 分钟」写进与 UnlockGate 同一套 unlockWindows 机制，
     * GuardService/HandPolicy 会直接执行放行，不需要联网、不需要同步 state.json。
     * 同包重复兑换取最晚到期时间（不叠加，防止囤积密钥无限续命）。
     * @return 每项 (包名, 到期毫秒)
     */
    fun applyReward(grants: List<Pair<String, Int>>, nonceHex: String, keyId: String,
                    nowMs: Long = System.currentTimeMillis()): List<Pair<String, Long>> {
        val out = mutableListOf<Pair<String, Long>>()
        grants.forEachIndexed { i, (pkg, minutes) ->
            val until = nowMs + minutes * 60_000L
            markVerified("reward-" + keyId + "-" + i, "reward-" + nonceHex + "-" + i, until, listOf(pkg))
            out += pkg to until
        }
        val s = redeemedNonces().toMutableSet(); s.add(nonceHex)
        p.edit().putStringSet(KEY_REDEEMED_NONCES, s).apply()
        return out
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

    /** ADR-0027：清单回传结果由 InventoryWorker 写，AppsScreen 读它显示真实状态，不再硬编码「已回传」。 */
    fun markInventory(code: Int, count: Int) = p.edit()
        .putLong(KEY_INVENTORY_AT, System.currentTimeMillis())
        .putInt(KEY_INVENTORY_CODE, code).putInt(KEY_INVENTORY_COUNT, count).apply()
    fun inventoryAt(): Long = p.getLong(KEY_INVENTORY_AT, 0L)
    fun inventoryCode(): Int = p.getInt(KEY_INVENTORY_CODE, 0)
    fun inventoryCount(): Int = p.getInt(KEY_INVENTORY_COUNT, 0)

    fun markSync(code: Int, detail: String = "") = p.edit()
        .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
        .putInt(KEY_LAST_CODE, code).putString(KEY_LAST_DETAIL, detail).apply()
    fun lastSyncAt(): Long = p.getLong(KEY_LAST_SYNC, 0L)
    fun lastSyncCode(): Int = p.getInt(KEY_LAST_CODE, 0)
    fun lastSyncDetail(): String = p.getString(KEY_LAST_DETAIL, "") ?: ""
    fun lastSyncFailureAlertAt(): Long = p.getLong(KEY_LAST_FAIL_ALERT, 0L)
    fun markSyncFailureAlert() = p.edit().putLong(KEY_LAST_FAIL_ALERT, System.currentTimeMillis()).apply()

    /** ADR-0033：详细日志的自动上传开关与上次成功时间，设置页是唯一入口。 */
    fun autoLogUpload(): Boolean = p.getBoolean(KEY_AUTO_LOG, true)
    fun setAutoLogUpload(on: Boolean) = p.edit().putBoolean(KEY_AUTO_LOG, on).apply()
    fun logUploadAt(): Long = p.getLong(KEY_LOG_UPLOAD_AT, 0L)
    fun markLogUploadAt() = p.edit().putLong(KEY_LOG_UPLOAD_AT, System.currentTimeMillis()).apply()

    companion object {
        private const val KEY_ETAG = "etag"; private const val KEY_VERSION = "version"
        private const val KEY_SNAPSHOT = "snapshot"; private const val KEY_TOKEN = "pat"
        private const val KEY_NONCES = "nonces"; private const val KEY_VERIFIED = "verified_unlocks"
        private const val KEY_WATERMARK = "watermark"; private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LAST_CODE = "last_code"; private const val KEY_WINDOWS = "unlock_windows"
        private const val KEY_DEVICE_HASH = "device_hash"
        private const val KEY_ANNOUNCED_TASKS = "announced_tasks"
        private const val KEY_LAST_REVIEW_VERSION = "last_review_version"
        private const val KEY_LAST_DETAIL = "last_sync_detail"
        private const val KEY_LAST_FAIL_ALERT = "last_fail_alert"
        private const val KEY_KNOWN_MANAGED = "known_managed"
        private const val KEY_LOG_TOKEN = "log_pat"
        private const val KEY_MANAGED = "managed_packages"
        private const val KEY_PANEL_HTML = "panel_html"
        private const val KEY_PANEL_VERSION = "panel_version"
        private const val KEY_INVENTORY_AT = "inventory_at"
        private const val KEY_INVENTORY_CODE = "inventory_code"
        private const val KEY_INVENTORY_COUNT = "inventory_count"
        private const val KEY_REDEEMED_NONCES = "redeemed_reward_nonces"
        private const val KEY_SETUP_DONE = "setup_done"
        private const val KEY_SETUP_STEP = "setup_step"
        private const val KEY_SETUP_SKIPPED = "setup_skipped"
        private const val KEY_AUTO_LOG = "auto_log_upload"
        private const val KEY_LOG_UPLOAD_AT = "log_upload_at"
        const val RELAY_OWNER = "zjh1934"
        const val RELAY_REPO = "short-range-system-relay"
    }
}
