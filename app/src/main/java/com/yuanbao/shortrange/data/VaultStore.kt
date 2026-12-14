package com.yuanbao.shortrange.data

import android.content.Context

/**
 * 藏宝箱（ADR-0031）：宿主自己用的卡券库存。
 *
 * 分工：AI 在对话窗口发密钥 → 宿主「存入宝箱」→ 点开被拦应用时从宝箱选卡 →
 * 离线验签 → 写入放行窗口 → 到点强杀。存卡**只做验签不消费 nonce**，
 * 所以卡在宝箱里仍是「未使用」，用时才兑换（一把一次）。
 *
 * 密钥明文用 AndroidKeystore 加密（复用 TokenVault），不回显、不写日志、不上传中转仓。
 * 行格式固定，任何解析失败的坏行直接丢弃，不让界面卡死。
 */
class VaultStore(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("vault_cards", Context.MODE_PRIVATE)

    data class Card(
        val id: String, val cipherText: String, val grants: List<Pair<String, Int>>,
        val redeemBeforeSec: Long, val addedAtMs: Long, val usedAtMs: Long, val label: String
    ) {
        /** 三态：已用 > 过期 > 可用。过期判定用密钥自带的签发方时间，不信任本机日历以外的东西。 */
        fun state(nowSec: Long): State = when {
            usedAtMs > 0L -> State.USED
            redeemBeforeSec in 1 until nowSec -> State.EXPIRED
            else -> State.USABLE
        }
    }

    enum class State { USABLE, USED, EXPIRED }

    private fun prefs() = p

    fun cards(): List<Card> =
        (prefs().getString(KEY_LINES, "") ?: "").split("\n").mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val a = line.split("|")
            if (a.size < 7) return@mapNotNull null
            runCatching {
                val grants = a[2].split(",").filter { it.isNotBlank() }.mapNotNull { g ->
                    val kv = g.split(":")
                    if (kv.size != 2) null else kv[0] to kv[1].toInt()
                }
                Card(a[0], a[1], grants, a[3].toLong(), a[4].toLong(), a[5].toLong(), a[6])
            }.getOrNull()
        }

    private fun save(list: List<Card>) {
        val lines = list.map { c ->
            listOf(c.id, c.cipherText,
                c.grants.joinToString(",") { it.first + ":" + it.second },
                c.redeemBeforeSec, c.addedAtMs, c.usedAtMs, c.label).joinToString("|")
        }
        prefs().edit().putString(KEY_LINES, lines.joinToString("\n")).apply()
    }

    /** 存卡前调用方必须已用 RewardKey.redeem 验签成功；这里只落库，不做授权判定。 */
    fun add(text: String, grants: List<Pair<String, Int>>, redeemBeforeSec: Long,
            keyId: String, label: String): Boolean {
        val all = cards().toMutableList()
        if (all.any { it.id == keyId }) return false
        val cipher = runCatching { TokenVault.encrypt(text.trim()) }.getOrDefault("")
        if (cipher.isEmpty()) return false
        all.add(Card(keyId, cipher, grants, redeemBeforeSec, System.currentTimeMillis(), 0L,
            label.replace("|", "").take(40)))
        save(all)
        return true
    }

    fun text(id: String): String = cards().firstOrNull { it.id == id }?.let {
        runCatching { TokenVault.decrypt(it.cipherText) }.getOrDefault("")
    } ?: ""

    fun markUsed(id: String) {
        save(cards().map { if (it.id == id) it.copy(usedAtMs = System.currentTimeMillis()) else it })
    }

    fun usable(nowSec: Long = System.currentTimeMillis() / 1000): List<Card> =
        cards().filter { it.state(nowSec) == State.USABLE }.sortedByDescending { it.addedAtMs }

    fun clearExpired(nowSec: Long = System.currentTimeMillis() / 1000) {
        save(cards().filter { it.state(nowSec) != State.EXPIRED })
    }

    fun remove(id: String) = save(cards().filterNot { it.id == id })

    companion object {
        private const val KEY_LINES = "lines"
        /** 转发纯函数，卡面命名口径只有一处（RewardKey.labelOf）。 */
        fun labelOf(grants: List<Pair<String, Int>>): String =
            com.yuanbao.shortrange.verify.RewardKey.labelOf(
                grants.map { com.yuanbao.shortrange.verify.RewardKey.Grant(it.first, it.second) })
    }
}
