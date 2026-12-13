package com.yuanbao.shortrange.verify

import android.util.Base64
import com.google.crypto.tink.subtle.Ed25519Verify
import com.yuanbao.shortrange.data.UnlockItem
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * Ed25519 离线验签（ADR-0003 落地）。私钥只在 workspace，APK 里只有公钥。
 * 验签顺序不可省：公钥指纹多点校验 → 规范化串 → 验签 → 设备绑定 →
 * nonce 防重放 → 撤销名单 → 有效期 → 单调水位由 SyncStore 负责。
 */
object SignatureVerifier {
    const val PUBKEY_B64 = "hFVV+X3V7QmZfQogNDV1kiBnGnys0OgMvU6mkfkfwvs="
    const val PUBKEY_SHA256 = "F2DB8F5ADFCBB4BD81BFD4A601F0234477FB3816639251276F54F12C3FDD8FC4"

    fun fingerprint(pub: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(pub).joinToString("") { "%02X".format(it) }

    /** 公钥指纹多点校验：常量与资源各存一份，防止单点替换内置公钥。 */
    fun builtInKeyValid(extraFingerprint: String = PUBKEY_SHA256): Boolean = runCatching {
        val pub = Base64.decode(PUBKEY_B64, Base64.DEFAULT)
        pub.size == 32 && fingerprint(pub) == PUBKEY_SHA256 && fingerprint(pub) == extraFingerprint
    }.getOrDefault(false)

    /** 与 tools/sign_unlock.py 完全一致的规范化串，字段顺序与编码固定，避免歧义。 */
    fun canonical(u: UnlockItem): String = listOf(
        u.id, u.taskId, u.packages.sorted().joinToString(","), u.until, u.nonce, u.deviceHash
    ).joinToString("|")

    fun untilMillis(iso: String): Long? = runCatching {
        OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    }.getOrDefault(null)?.takeIf { true }

    fun verify(
        u: UnlockItem,
        nowWallMs: Long,
        deviceHash: String,
        seenNonce: (String) -> Boolean,
        revoked: (String) -> Boolean,
        extraFingerprint: String = PUBKEY_SHA256
    ): Boolean {
        if (!builtInKeyValid(extraFingerprint)) return false
        if (u.sig.isBlank() || u.nonce.isBlank() || u.packages.isEmpty()) return false
        val sig = runCatching { Base64.decode(u.sig, Base64.DEFAULT) }.getOrNull() ?: return false
        if (sig.size != 64) return false
        val pub = runCatching { Base64.decode(PUBKEY_B64, Base64.DEFAULT) }.getOrNull() ?: return false
        val ok = runCatching {
            Ed25519Verify(pub).verify(sig, canonical(u).toByteArray(Charsets.UTF_8)); true
        }.getOrDefault(false)
        if (!ok) return false
        // deviceHash 为空表示本次不启用设备绑定（配置期用），非空则必须匹配
        if (u.deviceHash.isNotBlank() && u.deviceHash != deviceHash) return false
        if (seenNonce(u.nonce)) return false
        if (revoked(u.id)) return false
        val until = untilMillis(u.until) ?: return false
        return until > nowWallMs
    }
}
