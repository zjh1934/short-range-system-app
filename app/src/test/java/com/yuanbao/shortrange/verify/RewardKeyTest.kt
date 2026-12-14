package com.yuanbao.shortrange.verify

import org.junit.Assert.*
import org.junit.Test

/**
 * ADR-0029：Kotlin 侧离线验签与中转仓 tools/issue_reward_key.py 的跨语言一致性，
 * 以及「改一个字符就拒、过期拒、重放拒、换设备拒、陌生包拒、改时间拒」的拒绝面。
 * 固定向量由签发脚本用 --issued 1797220800 --nonce 12345678 生成。
 */
class RewardKeyTest {
    companion object {
        const val KEY2 =
            "SR1-0406P7V9-R1NJ1ET0-28T5CY02-C9M3GER0-3SQDWDD3-00YCJF0E-K6FAMYPZ-2JR0P05D-BETE25JP-0TSWCDZJ-RT383Q2D-Z6W1J994-C355P4XA-1WXHZ6Y3-XPWMDVJD-KVB1TXR6-HF2FTZNK-RD3CDK1V-0C"
        const val KEY1_BOUND =
            "SR1-040PP7V9-R1NHZFH0-NAXWSQ81-C9M3GER0-5PNWVVR1-4D2PF2CA-7CGTMZSP-E0HJQ7NM-HASED1EK-TC31J0GR-5FTPGGP2-BEZ496BN-3SE7218B-K8EHEBKM-RJW28HH3-NWBF6RDY-M6FCHRBX-7SZSM7B3-2H4GW"
        const val ISSUED = 1797220800L
        val PKGS = setOf("com.ss.android.ugc.aweme", "com.example.hongguo")
    }

    private fun ok(text: String = KEY2, now: Long = ISSUED + 3600,
                   pkgs: Set<String> = PKGS, device: String = "", seen: Set<String> = emptySet(),
                   skew: Boolean = false) = RewardKey.redeem(text, now, pkgs, device, seen, skew)

    @Test fun `脚本签发的双包密钥 APP 离线认`() {
        val r = ok()
        assertTrue(r is RewardKey.Result.Success)
        r as RewardKey.Result.Success
        assertEquals(2, r.grants.size)
        assertEquals("com.ss.android.ugc.aweme", r.grants[0].packageName)
        assertEquals(30, r.grants[0].minutes)
        assertEquals("com.example.hongguo", r.grants[1].packageName)
        assertEquals(60, r.grants[1].minutes)
        assertEquals("12345678", r.nonceHex)
    }

    @Test fun `连字符大小写空格都不影响兑换`() {
        val messy = KEY2.lowercase().replace("-", " ").replace("sr1", "SR1")
        assertTrue(ok(messy) is RewardKey.Result.Success)
    }

    @Test fun `改一个字符就拒签`() {
        val broken = KEY2.replace("0406P7V9", "0406P7V0")
        assertTrue(ok(broken) is RewardKey.Result.Failure)
    }

    @Test fun `截断密钥拒绝`() =
        assertTrue(ok(KEY2.substring(0, KEY2.length - 20)) is RewardKey.Result.Failure)

    @Test fun `超过兑换期作废`() =
        assertTrue(ok(now = ISSUED + 24 * 3600 + 1) is RewardKey.Result.Failure)

    @Test fun `签发时间在未来且超出容差拒绝`() =
        assertTrue(ok(now = ISSUED - 600) is RewardKey.Result.Failure)

    @Test fun `同一把密钥不能兑第二次`() =
        assertTrue(ok(seen = setOf("12345678")) is RewardKey.Result.Failure)

    @Test fun `本机时间被改动拒绝兑换`() =
        assertTrue(ok(skew = true) is RewardKey.Result.Failure)

    @Test fun `密钥里的包不在本机候选名单时拒绝`() =
        assertTrue(ok(pkgs = setOf("com.ss.android.ugc.aweme")) is RewardKey.Result.Failure)

    @Test fun `绑定设备的密钥在正确设备上通过`() {
        val r = ok(KEY1_BOUND, now = ISSUED + 3600, device = "ABCDEF0123456789")
        assertTrue(r is RewardKey.Result.Success)
        r as RewardKey.Result.Success
        assertEquals(1, r.grants.size); assertEquals(45, r.grants[0].minutes)
    }

    @Test fun `绑定设备的密钥换设备拒绝`() =
        assertTrue(ok(KEY1_BOUND, device = "FFFFFFFFFFFFFFFF") is RewardKey.Result.Failure)

    @Test fun `绑定设备的密钥不提供指纹也拒绝`() =
        assertTrue(ok(KEY1_BOUND) is RewardKey.Result.Failure)

    @Test fun `兑换截止可读且等于签发后24小时`() {
        assertEquals(ISSUED + 24 * 3600, RewardKey.expiryOf(KEY2))
        assertEquals(0L, RewardKey.expiryOf("SR1-not-valid!"))
    }

    @Test fun `卡面名字单包用短名多包显示应用数`() {
        assertEquals("aweme 30 分钟卡", RewardKey.labelOf(listOf(RewardKey.Grant("com.ss.android.ugc.aweme", 30))))
        assertEquals("2 应用 30 分钟卡", RewardKey.labelOf(listOf(
            RewardKey.Grant("com.ss.android.ugc.aweme", 30),
            RewardKey.Grant("com.example.hongguo", 30))))
        assertEquals("空卡", RewardKey.labelOf(emptyList()))
    }

    @Test fun `解码与编码尺寸自洽`() {
        val b = RewardKey.decode(KEY2)!!
        assertEquals(91, b.size)   // 27 载荷 + 64 签名
        assertTrue(RewardKey.decode("SR1-not-valid!") == null)
    }
}
