package com.yuanbao.shortrange.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.tts.SystemSpeaker
import com.yuanbao.shortrange.ui.SystemCopy
import com.yuanbao.shortrange.util.Notifications
import com.yuanbao.shortrange.verify.SnapshotSeal
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.verify.DeviceIdentity
import com.yuanbao.shortrange.verify.UnlockGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** 单文件条件请求 + 幂等落库 + 退避交给 WorkManager（跨进程死亡/重启仍生效）。 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = SyncStore(applicationContext)
        when (val r = RelayClient(store).fetch(SyncStore.RELAY_OWNER, SyncStore.RELAY_REPO)) {
            is RelayClient.FetchResult.NotModified -> {
                store.markSync(304, SystemCopy.syncResult(304))   // 304 不解析、不记失败、不动退避
                com.yuanbao.shortrange.data.RefreshBus.bump()
                Result.success()
            }
            is RelayClient.FetchResult.Changed -> {
                // ADR-0018：整份快照封印校验，失败即拒绝，回落最后已知已验签快照
                if (!SnapshotSeal.verify(r.snapshot)) {
                    val msg = "叮——快照封印校验失败，已拒绝整份指令，回落上次已验签状态。"
                    store.markSync(422, msg)
                    LogBook.append(applicationContext, "seal_reject", detail = msg, version = r.snapshot.version, code = 422)
                    SystemSpeaker(applicationContext).announce(msg)
                    com.yuanbao.shortrange.data.RefreshBus.bump()
                    return@withContext Result.success()
                } else if (r.snapshot.version <= store.version()) {
                    // version 必须单调，拒绝回退快照
                    store.save(r.etag, store.version(), r.rawJson)
                } else {
                    store.save(r.etag, r.snapshot.version, r.rawJson)
                    // ADR-0025：只有验签通过的快照才能改本机名单镜像；策略由系统侧决定
                    // ADR-0025/0028：只有验签通过的快照才能改本机名单镜像；
                    // 名单 = 锁策略 + 放行规则涉及的包，与 HandPolicy.managedOf 口径一致
                    store.saveManagedPackages(
                        (r.snapshot.lockPolicy.packages +
                            r.snapshot.hand.rules.flatMap { it.packages }).toSet())
                    val deviceHash = DeviceIdentity.hash(applicationContext)
                    store.saveDeviceHash(deviceHash)
                    for (v in UnlockGate.evaluate(r.snapshot, store, deviceHash)) {
                        store.markVerified(v.item.id, v.item.nonce, v.untilMs, v.item.packages)
                    }
                    val speaker = SystemSpeaker(applicationContext)
                    // 新公告优先：一条任务只播报一次（去重表），播报词用系统侧 tts_line
                    val fresh = r.snapshot.tasks.filter {
                        it.status == "issued" && it.id !in store.announcedTaskIds()
                    }
                    if (fresh.isNotEmpty()) {
                        val line = SystemCopy.announce(fresh.first())
                        speaker.announce(line)
                        Notifications.notify(applicationContext, Notifications.ID_TASK,
                            Notifications.taskNotification(applicationContext,
                                "${SystemCopy.DING}${SystemCopy.typeLabel(fresh.first().type)}任务已发布", line))
                        fresh.forEach { store.markAnnounced(it.id) }
                    } else {
                        val lastReview = r.snapshot.reviews.lastOrNull()
                        if (lastReview != null && lastReview.version > store.lastAnnouncedReviewVersion()) {
                            speaker.announce(
                                if (lastReview.result == "approved") SystemCopy.approved(lastReview.reason)
                                else SystemCopy.rejected(lastReview.reason)
                            )
                            store.markAnnouncedReviewVersion(lastReview.version)
                        } else {
                            val legacy = r.snapshot.tts.firstOrNull()?.text
                            if (!legacy.isNullOrBlank()) speaker.announce(legacy)
                            else speaker.announce(SystemCopy.statusUpdated())
                        }
                    }
                }
                store.markSync(200, SystemCopy.syncResult(200) + " 当前 V${r.snapshot.version}")
                LogBook.append(applicationContext, "sync_result", detail = "已接收系统指令 V" + r.snapshot.version,
                    version = r.snapshot.version, code = 200)
                LogUploadWorker.enqueue(applicationContext)
                InventoryWorker.enqueue(applicationContext)
                // ADR-0030：把新快照的 hand.rules 编译成本机单调钟窗口、解冻生效包、排精确闹钟
                com.yuanbao.shortrange.engine.EngineActions.onSnapshot(applicationContext, r.snapshot)
                com.yuanbao.shortrange.data.RefreshBus.bump()
                Result.success()
            }
            is RelayClient.FetchResult.Failure -> {
                val detail = SystemCopy.syncResult(r.code, r.message)
                store.markSync(r.code, detail)
                LogBook.append(applicationContext, "sync_result", detail = detail, code = r.code)
                com.yuanbao.shortrange.data.RefreshBus.bump()
                // 失败也要有宿主可见反馈：5 分钟节流，不刷屏
                val now = System.currentTimeMillis()
                if (now - store.lastSyncFailureAlertAt() > 5 * 60_000L) {
                    store.markSyncFailureAlert()
                    Notifications.notify(applicationContext, Notifications.ID_SYNC,
                        Notifications.simple(applicationContext, Notifications.CHANNEL_WARN,
                            "${SystemCopy.DING}指令接收失败", detail))
                }
                // 401/404 多为凭据/授权问题（私有仓 404≈未授权）：保持锁定态，不空转重试
                if (r.code == -1 || r.code == 403 || r.code == 429 || r.code >= 500) Result.retry()
                else Result.success()
            }
        }
    }

    companion object {
        const val UNIQUE_ONE_SHOT = "relay-sync"
        const val UNIQUE_PERIODIC = "relay-sync-periodic"

        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** 事件触发（开屏/推送/进前台/手动）：唯一工作名 KEEP 防抖。 */
        fun enqueue(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(UNIQUE_ONE_SHOT, ExistingWorkPolicy.KEEP, req)
        }

        /** 基线：WorkManager 周期下限 15 分钟，永不精确；绝大多数是 304，配额≈0。 */
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
