package com.yuanbao.shortrange.engine

import android.content.Context
import com.yuanbao.shortrange.apps.InstalledApps
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.RefreshBus
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.VaultStore
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.verify.DeviceIdentity
import com.yuanbao.shortrange.verify.RewardKey

/**
 * 奖励密钥唯一编排入口（ADR-0031）：兑换页、藏宝箱、拦截闸门三处共用一套判定与落库。
 * 之前三处各写一遍 redeem → applyReward → 排闹钟，很容易出现「某条链忘了排到期强杀」。
 *
 * 纯验签逻辑仍在 RewardKey.redeem（可 JVM 单测），这里只负责 Android 上下文、落库与执行端接线。
 */
object RewardRedeemer {
    data class Outcome(
        val ok: Boolean, val message: String,
        val applied: List<Pair<String, Long>> = emptyList(),
        val grants: List<RewardKey.Grant> = emptyList(),
        val keyId: String = "", val expirySec: Long = 0L
    )

    /** 本机候选包名：已装应用 + 系统下发名单镜像 + 最后已知名单；密钥不能授权陌生包。 */
    private fun known(ctx: Context): Set<String> {
        val store = SyncStore(ctx)
        return InstalledApps.launcherApps(ctx).map { it.packageName }.toSet() +
            store.managedPackages() + store.lastKnownManaged()
    }

    private fun parse(ctx: Context, text: String): RewardKey.Result {
        val store = SyncStore(ctx)
        return RewardKey.redeem(
            text = text, nowSec = System.currentTimeMillis() / 1000,
            knownPackages = known(ctx),
            deviceFingerprint = DeviceIdentity.hash(ctx).take(16),
            seenNonces = store.redeemedNonces(),
            clockSkew = ClockGuard.check(ctx))
    }

    /**
     * 兑换并立即放行。@param requirePkg 非空时（拦截闸门）密钥必须包含这个包，
     * 否则会出现「拿抖音卡开红果」的越权放行。
     */
    fun apply(ctx: Context, text: String, requirePkg: String? = null): Outcome {
        val r = parse(ctx, text)
        if (r is RewardKey.Result.Failure) {
            LogBook.append(ctx, "reward_reject", detail = "密钥被拒绝：" + r.reason, code = 422)
            return Outcome(false, r.reason)
        }
        val ok = r as RewardKey.Result.Success
        if (requirePkg != null && requirePkg.isNotBlank() && requirePkg !in ok.grants.map { it.packageName }) {
            LogBook.append(ctx, "gate_reject", pkg = requirePkg, detail = "卡券包名与拦截目标不符", code = 422)
            return Outcome(false, "这张卡不含「" + requirePkg.substringAfterLast('.') + "」，换一张",
                grants = ok.grants, keyId = ok.keyId)
        }
        val store = SyncStore(ctx)
        val applied = store.applyReward(ok.grants.map { it.packageName to it.minutes }, ok.nonceHex, ok.keyId)
        EngineActions.onRewardApplied(ctx, applied)
        LogBook.append(ctx, "reward_redeem",
            detail = "密钥 " + ok.keyId + " 放行 " +
                ok.grants.joinToString("、") { it.packageName + " " + it.minutes + " 分钟" },
            code = 200)
        RefreshBus.bump()
        LogUploadWorker.enqueue(ctx)
        return Outcome(true,
            "叮——已放行 " + ok.grants.size + " 个应用，到点自动回封",
            applied, ok.grants, ok.keyId, RewardKey.expiryOf(text))
    }

    /** 存入藏宝箱：验签但不消费 nonce，卡保持「未使用」，用时才兑换。 */
    fun stash(ctx: Context, text: String): Outcome {
        val r = parse(ctx, text)
        if (r is RewardKey.Result.Failure) return Outcome(false, r.reason)
        val ok = r as RewardKey.Result.Success
        val grants = ok.grants.map { it.packageName to it.minutes }
        val label = VaultStore.labelOf(grants)
        val added = VaultStore(ctx).add(text.trim(), grants, RewardKey.expiryOf(text), ok.keyId, label)
        if (added) {
            LogBook.append(ctx, "vault_add", detail = "卡券入库：" + label, code = 200)
            RefreshBus.bump()
        }
        return Outcome(added,
            if (added) "叮——「" + label + "」已存入藏宝箱" else "这张卡已经在藏宝箱里",
            grants = ok.grants, keyId = ok.keyId, expirySec = RewardKey.expiryOf(text))
    }
}
