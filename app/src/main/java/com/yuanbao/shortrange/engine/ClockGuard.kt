package com.yuanbao.shortrange.engine

import android.content.Context
import android.os.SystemClock

/** 借鉴 Halt 的 ClockGuard.kt（MIT）：墙钟与单调时钟差值跳变 ⇒ 有人改了系统时间。 */
object ClockGuard {
    private const val PREFS = "clock_guard"
    private const val KEY_WALL = "last_wall"
    private const val KEY_ELAPSED = "last_elapsed"
    private const val TOLERANCE_MS = 60_000L

    fun check(context: Context): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastWall = p.getLong(KEY_WALL, 0L); val lastElapsed = p.getLong(KEY_ELAPSED, 0L)
        val now = System.currentTimeMillis(); val elapsed = SystemClock.elapsedRealtime()
        p.edit().putLong(KEY_WALL, now).putLong(KEY_ELAPSED, elapsed).apply()
        if (lastWall <= 0L || lastElapsed <= 0L || elapsed < lastElapsed) return false
        return kotlin.math.abs((now - lastWall) - (elapsed - lastElapsed)) > TOLERANCE_MS
    }
}
