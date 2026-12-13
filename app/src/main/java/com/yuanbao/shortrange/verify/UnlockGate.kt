package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UnlockItem

/** 阶段 3：结构校验 + Ed25519 验签，全部通过才写 verified 表。默认态是锁，任何失败都不放行。 */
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
                store.markVerified(u.id, u.nonce, until)
                out += Verified(u, until)
            }
        }
        return out
    }
}
