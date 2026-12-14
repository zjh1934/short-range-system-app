package com.yuanbao.shortrange.data

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import java.util.Calendar

/**
 * 用量权限的真实用途（ADR-0024）：把 UsageStatsManager 的当日前台时长变成
 * 可提交的 usage_stats 证据与「应用」页看得见的数字，不再只是权限打勾。
 * 单调时钟 elapsed 与墙钟一起带上，防改表；统计不到就如实返回 0，不编数字。
 */
object UsageEvidence {
    data class AppUsage(val packageName: String, val foregroundMs: Long)
    data class Report(
        val dayStartMs: Long,
        val nowMs: Long,
        val elapsedMs: Long,
        val apps: List<AppUsage>,
        val available: Boolean
    ) {
        val totalForegroundMs: Long get() = apps.sumOf { it.foregroundMs }
        fun of(pkg: String): Long = apps.firstOrNull { it.packageName == pkg }?.foregroundMs ?: 0L
    }

    fun today(ctx: Context): Report {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val now = System.currentTimeMillis()
        val mgr = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        val stats = runCatching {
            mgr?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now).orEmpty()
        }.getOrDefault(emptyList())
        // 同一包可能被拆成多条，合并取最大，避免重复计数
        val merged = LinkedHashMap<String, Long>()
        for (s in stats) {
            val fg = runCatching { s.totalTimeInForeground }.getOrDefault(0L)
            if (fg <= 0L) continue
            merged[s.packageName] = maxOf(merged[s.packageName] ?: 0L, fg)
        }
        return Report(
            dayStartMs = start, nowMs = now, elapsedMs = SystemClock.elapsedRealtime(),
            apps = merged.entries.filter { it.value > 0L }
                .sortedByDescending { it.value }
                .map { AppUsage(it.key, it.value) },
            available = stats.isNotEmpty()
        )
    }

    /** 人话格式，UI 与载荷共用，避免两处口径不一致。 */
    fun human(ms: Long): String = when {
        ms < 60_000L -> (ms / 1000L).toString() + " 秒"
        ms < 3_600_000L -> (ms / 60_000L).toString() + " 分钟"
        else -> String.format("%.1f 小时", ms / 3_600_000.0)
    }
}
