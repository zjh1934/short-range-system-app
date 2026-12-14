package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UnlockItem

/** 阶段 3：结构校验 + Ed25519 验签，返回通过项；落库由 SyncWorker 统一做（ADR-0028 去掉双重写）。 */
object UnlockGate {
    data class Verified(val item: UnlockItem, val untilMs: Long)

    fun evaluate(snapshot: Snapshot?, store: SyncStore, deviceHash: String): List<Verified> {
        val snap = snapshot ?: return emptyList()
        val revoked = snap.revocations.map { it.value }.toSet()
        val out = mutableListOf<Verified>()
        for (u in snap.unlocks) {
            if (store.isVerified(u.id)) continue
            val valid = SignatureVerifier.verify(
                u = u,
                nowWallMs = System.currentTimeMillis(),
                deviceHash = deviceHash,
                seenNonce = { store.seenNonce(it) },
                revoked = { revoked.contains(it) || revoked.contains(u.nonce) }
            )
            if (valid) {
                val until = SignatureVerifier.untilMillis(u.until) ?: continue
                out += Verified(u, until)
            }
        }
        return out
    }
}
