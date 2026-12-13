package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.Seal
import com.yuanbao.shortrange.data.Snapshot
import org.junit.Assert.*
import org.junit.Test

/** 与中转仓 tools/sign_state.py 的固定向量对齐：规范化串一致，签名可验，改字段即失效。 */
class SnapshotSealTest {
    private val vectorHash = "96aa8a83a49578b480b9c794ce3b95bcbfe709056b91454dd54bebf341fa0972"
    private val vectorSig = "P8YYXVkgcIW7xEzy2gpfp1LuIEnguT3eEz1Lk1z57+JEGvVrWt7Epi5f44EYy5yVIXR7zL4HJTYefuSMZxx2AA=="
    private fun base() = Snapshot(version = 3, updatedAt = "2026-12-14T00:00:00+08:00")

    @Test fun `规范化串与签名工具一致`() = assertEquals(vectorHash, SnapshotSeal.digestHex(base()))

    @Test fun `带合法封印的快照通过`() {
        val s = base().copy(seal = Seal("ed25519", "len-prefixed-v3", vectorHash, vectorSig))
        assertTrue(SnapshotSeal.verify(s))
    }

    @Test fun `改任何字段封印失效`() {
        val s = base().copy(version = 4, seal = Seal("ed25519", "len-prefixed-v3", vectorHash, vectorSig))
        assertFalse(SnapshotSeal.verify(s))
    }

    @Test fun `算法或规范化标识被降级则拒绝`() {
        assertFalse(SnapshotSeal.verify(base().copy(seal = Seal("", "len-prefixed-v3", vectorHash, vectorSig))))
        assertFalse(SnapshotSeal.verify(base().copy(seal = Seal("ed25519", "", vectorHash, vectorSig))))
    }

    @Test fun `旧协议无封印向后兼容`() = assertTrue(SnapshotSeal.verify(base()))

    @Test fun `签名长度不对拒绝`() =
        assertFalse(SnapshotSeal.verify(base().copy(seal = Seal("ed25519", "len-prefixed-v3", vectorHash, "AAAA"))))
}
