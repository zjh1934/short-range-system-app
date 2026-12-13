package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.Snapshot
import com.google.crypto.tink.subtle.Ed25519Verify
import java.security.MessageDigest
import java.util.Base64

/**
 * 整份快照封印（ADR-0018）：写日志凭据能改仓库文件，但改不了系统指令。
 * 规范化 `len-prefixed-v3`：把快照按固定顺序展平成叶子列表，每项 "<utf8字节长度>:<值>"，
 * 用 "|" 连接；对结果的 SHA-256（32 字节）做 Ed25519 验签。
 * 顺序必须与中转仓 tools/sign_state.py 的 leaves() 完全一致；seal 自身不参与签名。
 */
object SnapshotSeal {
    private const val ALGO = "ed25519"
    private const val CANON = "len-prefixed-v3"

    fun canonical(s: Snapshot): String {
        val L = mutableListOf<String>()
        fun add(x: Any) { L.add(x.toString()) }
        fun arr(items: List<String>) { add(items.size); items.forEach { add(it) } }
        add("v3"); add(s.version); add(s.updatedAt)
        add(s.lockPolicy.mode); arr(s.lockPolicy.packages.sorted()); arr(s.lockPolicy.whitelist.sorted())
        add(s.hand.default)
        val rules = s.hand.rules.sortedBy { it.id }; add(rules.size)
        for (r in rules) {
            add(r.id); arr(r.packages.sorted()); add(r.from); add(r.until); add(r.reason)
        }
        val p = s.panel
        add(p?.path ?: ""); add(p?.sha256 ?: ""); add(p?.version ?: 0)
        val tasks = s.tasks.sortedBy { it.id }; add(tasks.size)
        for (t in tasks) {
            add(t.id); add(t.title); add(t.type); add(t.difficulty); add(t.narrative)
            add(t.ttsLine); add(t.deadline); add(t.status); add(t.issuedAt)
            arr(t.evidence.sorted())
            add(t.penalty?.type ?: ""); add(t.penalty?.text ?: "")
            val rw = t.reward
            add(rw?.type ?: ""); arr(rw?.packages.orEmpty().sorted())
            add(rw?.minutes ?: 0); add(rw?.xp ?: 0); add(rw?.title ?: ""); add(rw?.text ?: "")
            add(t.xp)
        }
        val rev = s.reviews.sortedBy { it.taskId }; add(rev.size)
        for (r in rev) { add(r.taskId); add(r.submissionId); add(r.result); add(r.reason); add(r.version) }
        val un = s.unlocks.sortedBy { it.id }; add(un.size)
        for (u in un) {
            add(u.id); add(u.taskId); add(u.until); add(u.nonce); add(u.deviceHash); add(u.sig)
            arr(u.packages.sorted())
        }
        val rv = s.revocations.sortedBy { it.type + it.value }; add(rv.size)
        for (r in rv) { add(r.type); add(r.value) }
        val sys = s.system
        add(sys?.persona ?: ""); add(sys?.voice ?: "")
        val h = sys?.host
        add(h?.codename ?: ""); add(h?.title ?: "")
        add(h?.level ?: 0); add(h?.xp ?: 0); add(h?.xpToNext ?: 0)
        add(h?.streak ?: 0); add(h?.approvedTotal ?: 0)
        val bc = sys?.broadcast.orEmpty().sortedBy { it.id }; add(bc.size)
        for (b in bc) { add(b.id); add(b.kind); add(b.text) }
        val tt = s.tts.sortedBy { it.id }; add(tt.size)
        for (b in tt) { add(b.id); add(b.queue); add(b.text) }
        return L.joinToString("|") { v -> v.toByteArray(Charsets.UTF_8).size.toString() + ":" + v }
    }

    fun digestHex(s: Snapshot): String =
        MessageDigest.getInstance("SHA-256").digest(canonical(s).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** null seal = 旧协议未封印，向后兼容放行；一旦带 seal 必须验签通过。 */
    fun verify(s: Snapshot): Boolean {
        val seal = s.seal ?: return true
        if (seal.algorithm != ALGO || seal.canonicalization != CANON) return false
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical(s).toByteArray(Charsets.UTF_8))
        if (digest.joinToString("") { "%02x".format(it) } != seal.payloadSha256.lowercase()) return false
        val sig = runCatching { Base64.getDecoder().decode(seal.sig) }.getOrNull() ?: return false
        if (sig.size != 64) return false
        if (!SignatureVerifier.builtInKeyValid()) return false
        val pub = runCatching { Base64.getDecoder().decode(SignatureVerifier.PUBKEY_B64) }.getOrNull() ?: return false
        return runCatching { Ed25519Verify(pub).verify(sig, digest); true }.getOrDefault(false)
    }
}
