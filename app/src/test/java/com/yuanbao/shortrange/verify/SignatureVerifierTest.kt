package com.yuanbao.shortrange.verify

import com.yuanbao.shortrange.data.UnlockItem
import org.junit.Assert.*
import org.junit.Test

/** JVM 单测：合法签名通过，各种篡改/重放/过期/设备不匹配都拒绝。 */
class SignatureVerifierTest {
    private val now = 1_700_000_000_000L
    private fun item(sig: String = "%s", until: String = "2099-01-01T00:00:00+08:00",
                     nonce: String = "test-nonce-0001", device: String = "TESTDEVICEHASH",
                     pkgs: List<String> = listOf("com.example.game")) = UnlockItem(
        id = "test-unlock-1", taskId = "task-test", packages = pkgs,
        until = until, nonce = nonce, deviceHash = device,
        sig = if (sig == "%s") TV_SIG else sig
    )
    private fun verify(u: UnlockItem, seen: (String) -> Boolean = { false }, revoked: (String) -> Boolean = { false }) =
        SignatureVerifier.verify(u, now, "TESTDEVICEHASH", seen, revoked)

    @Test fun `内置公钥指纹自校验通过`() = assertTrue(SignatureVerifier.builtInKeyValid())
    @Test fun `指纹被篡改时拒绝`() = assertFalse(SignatureVerifier.builtInKeyValid("00" + SignatureVerifier.PUBKEY_SHA256.drop(2)))
    @Test fun `合法签名通过`() = assertTrue(verify(item()))
    @Test fun `改包名后验签失败`() = assertFalse(verify(item(pkgs = listOf("com.example.other"))))
    @Test fun `改到期时间后验签失败`() = assertFalse(verify(item(until = "2099-01-02T00:00:00+08:00")))
    @Test fun `已用过的nonce拒绝`() = assertFalse(verify(item(), seen = { true }))
    @Test fun `撤销名单拒绝`() = assertFalse(verify(item(), revoked = { true }))
    @Test fun `设备指纹不匹配拒绝`() = assertFalse(SignatureVerifier.verify(item(), now, "OTHERDEVICE", { false }, { false }))
    @Test fun `设备指纹为空时跳过绑定`() = assertTrue(SignatureVerifier.verify(item(device = "", sig = TV_SIG_EMPTY), now, "OTHERDEVICE", { false }, { false }))
    @Test fun `签名格式错误拒绝`() = assertFalse(verify(item(sig = "bm90LXNpZw==")))
    @Test fun `规范化串稳定`() = assertEquals(
        "test-unlock-1|task-test|com.example.game|2099-01-01T00:00:00+08:00|test-nonce-0001|TESTDEVICEHASH",
        SignatureVerifier.canonical(item())
    )
    @Test fun `ISO时间解析`() = assertNotNull(SignatureVerifier.untilMillis("2099-01-01T00:00:00+08:00"))

    companion object { const val TV_SIG = "1QdqZFB1T5Lc197S2A7m6IKMqGpWdfxk5VH2HDn2dBERLKv1oA0EModFo4M0nKMYQ/V8irnfscgAOUSvLSxRDg=="
        const val TV_SIG_EMPTY = "0x+dHzqYZ/zOT8dJwrVCSk9amtwKzZ57iY2pg7OYIBh3GVZzBroBbKa0HpBMqnhpZKOqn9iZCyM6zMSgfwFsCA==" }
}
