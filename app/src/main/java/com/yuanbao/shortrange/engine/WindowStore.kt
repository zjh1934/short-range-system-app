package com.yuanbao.shortrange.engine

import android.content.Context
import android.os.SystemClock

/**
 * 放行窗口落盘（ADR-0030）：进程被杀/重启后按单调钟恢复窗口，不依赖 Room。
 * 借鉴 Halt 的 `persistPendingSession()` 思路，但只存「已编译的本机到期时刻」。
 * 行格式固定，字段不含分隔符；任何解析失败的坏行直接丢弃，不让界面卡死。
 */
object WindowStore {
    private const val PREFS = "engine_windows"
    private const val KEY_LINES = "lines"
    private const val KEY_WALL = "baseline_wall"
    private const val KEY_ELAPSED = "baseline_elapsed"

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(ctx: Context, windows: List<WindowClock.ActiveWindow>) {
        val p = prefs(ctx)
        val lines = windows.map { w ->
            listOf(w.ruleId, w.pkg, w.startWallMs, w.expireWallMs, w.expireElapsedMs, w.durationMs, w.risk)
                .joinToString("|")
        }
        p.edit().putString(KEY_LINES, lines.joinToString("\n"))
            .putLong(KEY_WALL, System.currentTimeMillis())
            .putLong(KEY_ELAPSED, SystemClock.elapsedRealtime()).apply()
    }

    fun load(ctx: Context): List<WindowClock.ActiveWindow> =
        (prefs(ctx).getString(KEY_LINES, "") ?: "").split("\n").mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val a = line.split("|")
            if (a.size < 7) return@mapNotNull null
            runCatching {
                WindowClock.ActiveWindow(
                    ruleId = a[0], pkg = a[1],
                    startWallMs = a[2].toLong(), expireWallMs = a[3].toLong(),
                    expireElapsedMs = a[4].toLong(), durationMs = a[5].toLong(), risk = a[6]
                )
            }.getOrNull()
        }

    /** 清掉已到期的窗口行，并把时钟基准推进到当下。 */
    fun removeExpired(ctx: Context, nowElapsedMs: Long) = save(ctx, load(ctx).filter { it.expireElapsedMs > nowElapsedMs })

    fun baseline(ctx: Context): Pair<Long, Long> {
        val p = prefs(ctx)
        return p.getLong(KEY_WALL, 0L) to p.getLong(KEY_ELAPSED, 0L)
    }
}
