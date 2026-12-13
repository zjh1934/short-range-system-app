package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.UnlockItem

/**
 * 阶段 1 的解锁闸门骨架。
 * 注意：结构校验 ≠ 验签。Ed25519 公钥验签（Tink / BouncyCastle）与 deviceHash 绑定在阶段 3 接入，
 * 在此之前 verifiedUnlockIds 恒为空 ⇒ 任何 unlock 指令都不放行（默认态是锁，见 ADR-0003）。
 */
object UnlockGate {
    fun structurallyValid(u: UnlockItem, nowIso: String, seenNonce: (String) -> Boolean, revoked: (String) -> Boolean): Boolean =
        u.sig.isNotBlank() &&
        u.nonce.isNotBlank() && !seenNonce(u.nonce) &&
        !revoked(u.id) &&
        u.until > nowIso &&
        u.packages.isNotEmpty()

    fun candidates(snapshot: Snapshot?): List<UnlockItem> = snapshot?.unlocks.orEmpty()
}
