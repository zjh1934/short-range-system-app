package com.yuanbao.shortrange.verify

import com.google.crypto.tink.subtle.Ed25519Verify
import java.security.MessageDigest
import java.util.Base64

/**
 * ADR-0029 奖励密钥：**离线**兑换与验签的唯一判定点。
 *
 * 任务发布与验收都在对话窗口；奖励是我在对话里给的一串密钥。
 * 宿主把它粘进 APP，APP 只用内置公钥本地验签，不联网、不查中转仓、不认口头授权。
 * 密钥自己携带「哪些应用、各多久、最晚何时兑换、是否绑定本设备」，
 * 构造见中转仓 tools/issue_reward_key.py；私钥只在系统侧脚本，APK 里没有。
 *
 * 纯函数：不碰 Android 对象，可 JVM 单测；落库由 SyncStore.applyReward 做。
 */
object RewardKey {
    const val PREFIX = "SR1-"
    private const val VERSION = 0x01
    private const val FLAG_DEVICE_BOUND = 0x01
    private const val SIG_LEN = 64
    private const val MAX_GRANTS = 6
    private const val MAX_MINUTES = 240
    private const val CLOCK_TOLERANCE_SEC = 300L
    private val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    data class Grant(val packageName: String, val minutes: Int)

    sealed interface Result {
        data class Success(val grants: List<Grant>, val nonceHex: String, val keyId: String) : Result
        data class Failure(val reason: String) : Result
    }

    /** Crockford Base32 解码：去前缀/连字符/空白、大小写不敏感、宽容 I/L/O/U 手输误认。 */
    fun decode(text: String): ByteArray? {
        val s = buildString {
            for (c in text.uppercase()) {
                when (c) {
                    '-', ' ', '\t', '\r', '\n' -> {}
                    'I', 'L' -> append('1')
                    'O', 'U' -> append('0')
                    else -> append(c)
                }
            }
        }.removePrefix("SR1")
        if (s.isEmpty()) return null
        var bits = 0
        var nbits = 0
        val out = mutableListOf<Byte>()
        for (c in s) {
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            bits = (bits shl 5) or v
            nbits += 5
            if (nbits >= 8) {
                nbits -= 8
                out.add(((bits shr nbits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private fun u32(b: ByteArray, p: Int): Long =
        ((b[p].toInt() and 0xFF).toLong() shl 24) or
            ((b[p + 1].toInt() and 0xFF).toLong() shl 16) or
            ((b[p + 2].toInt() and 0xFF).toLong() shl 8) or
            (b[p + 3].toInt() and 0xFF).toLong()

    private fun u16(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 0xFF) shl 8) or (b[p + 1].toInt() and 0xFF)

    private fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    /** ADR-0031 藏宝箱：卡面名字，纯函数可 JVM 单测；单包用应用短名，多包显示应用数。 */
    fun labelOf(grants: List<Grant>): String {
        if (grants.isEmpty()) return "空卡"
        val mins = grants.first().minutes
        val name = if (grants.size == 1) grants.first().packageName.substringAfterLast('.')
            .ifBlank { grants.first().packageName } else grants.size.toString() + " 应用"
        return name + " " + mins + " 分钟卡"
    }

    /** ADR-0031 藏宝箱：只读「兑换截止」用于卡片过期态展示，不做任何授权判定。 */
    fun expiryOf(text: String): Long {
        val b = decode(text) ?: return 0L
        if (b.size < 15 + 6 + SIG_LEN) return 0L
        return u32(b, 6)
    }

    /**
     * 兑换判定。顺序不可省：解码 → 结构 → **先验签再信字段** → 时间/时钟/设备/包名/重放。
     * @param knownPackages 本机可授权的候选包名（系统名单镜像 + 已装应用），密钥不能凭空授权陌生包
     * @param deviceFingerprint APP 诊断页 deviceHash 前 16 位；空表示本机未提供
     * @param seenNonces 已消费过的密钥 nonce（hex）
     * @param clockSkew 由 ClockGuard 给出，改系统时间时拒绝兑换
     */
    fun redeem(
        text: String,
        nowSec: Long,
        knownPackages: Set<String>,
        deviceFingerprint: String = "",
        seenNonces: Set<String> = emptySet(),
        clockSkew: Boolean = false,
        publicKey: ByteArray = Base64.getDecoder().decode(SignatureVerifier.PUBKEY_B64)
    ): Result {
        val blob = decode(text) ?: return Result.Failure("密钥格式不对，复制完整一串再试")
        if (blob.size < 15 + 6 + SIG_LEN) return Result.Failure("密钥不完整，确认没有漏掉中间几段")
        val payload = blob.copyOfRange(0, blob.size - SIG_LEN)
        val sig = blob.copyOfRange(blob.size - SIG_LEN, blob.size)
        val version = payload[0].toInt() and 0xFF
        if (version != VERSION) return Result.Failure("这把密钥版本太新，请更新 APP")

        // 先验签：任何字段都必须在验签通过后才被信任
        val ok = runCatching {
            Ed25519Verify(publicKey).verify(sig, payload)
            true
        }.getOrDefault(false)
        if (!ok) return Result.Failure("密钥不是系统签发的，或已被改动")

        val flags = payload[1].toInt() and 0xFF
        val issuedAt = u32(payload, 2)
        val redeemBefore = u32(payload, 6)
        val nonce = u32(payload, 10)
        val count = payload[14].toInt() and 0xFF
        val bound = (flags and FLAG_DEVICE_BOUND) != 0
        val grantsBytes = 15 + count * 6 + if (bound) 8 else 0
        if (count !in 1..MAX_GRANTS || payload.size != grantsBytes)
            return Result.Failure("密钥内容损坏")
        if (issuedAt > nowSec + CLOCK_TOLERANCE_SEC)
            return Result.Failure("密钥的签发时间还没到，检查本机时间")
        if (nowSec > redeemBefore)
            return Result.Failure("密钥已过兑换期（签发后 " +
                ((redeemBefore - issuedAt) / 3600).toString() + " 小时内有效），找系统重开一把")
        if (clockSkew) return Result.Failure("本机时间被改动过，先把时间调准再兑换")

        val byHash = knownPackages.associateBy { hex(sha256(it.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)) }
        val grants = mutableListOf<Grant>()
        for (i in 0 until count) {
            val p = 15 + i * 6
            val h = hex(payload.copyOfRange(p, p + 4))
            val minutes = u16(payload, p + 4)
            if (minutes !in 1..MAX_MINUTES) return Result.Failure("密钥里的时长超出上限")
            val pkg = byHash[h] ?: return Result.Failure("密钥里有本机受管清单之外的应用")
            grants += Grant(pkg, minutes)
        }
        if (bound) {
            val expected = payload.copyOfRange(15 + count * 6, 15 + count * 6 + 8)
            if (deviceFingerprint.isBlank() || deviceFingerprint.take(16).uppercase() != hex(expected).uppercase())
                return Result.Failure("这把密钥绑定了另一台设备")
        }
        val nonceHex = "%08x".format(nonce)
        if (seenNonces.contains(nonceHex)) return Result.Failure("这把密钥已经用过了，一把只能兑一次")

        return Result.Success(grants, nonceHex, hex(sha256(blob).copyOfRange(0, 4)))
    }
}
