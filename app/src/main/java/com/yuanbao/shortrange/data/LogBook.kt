package com.yuanbao.shortrange.data

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 详细日志本地队列（ADR-0018）：JSONL 环形缓冲，脱敏，批量上传成功后才清段。
 * 不记令牌全文、不记私钥、不记 HTML 原文。
 */
object LogBook {
    private const val MAX_LINES = 500
    private const val PREFIXES = "ghp_,github_pat_,gho_,ghu_,ghs_,ghr_"

    fun device(ctx: Context): String = runCatching {
        SyncStore(ctx).deviceHash().take(8).ifBlank { "unknown" }
    }.getOrDefault("unknown")

    private fun file(ctx: Context): File =
        File(ctx.applicationContext.filesDir, "logs").apply { mkdirs() }.let { File(it, "queue.jsonl") }

    private fun scrub(s: String): String {
        var out = s
        for (p in PREFIXES.split(",")) {
            while (true) {
                val i = out.indexOf(p)
                if (i < 0) break
                var j = i + p.length
                while (j < out.length && (out[j].isLetterOrDigit() || out[j] == '_')) j++
                out = out.substring(0, i) + "••••" + out.substring(j)
            }
        }
        return out
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r")

    fun append(ctx: Context, kind: String, pkg: String = "", detail: String = "", version: Int = 0, code: Int = 0) {
        val ts = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(System.currentTimeMillis()).atOffset(ZoneOffset.UTC))
        val line = "{\"ts\":\"" + esc(ts) + "\",\"elapsed\":" + SystemClock.elapsedRealtime() +
            ",\"kind\":\"" + esc(kind) + "\",\"pkg\":\"" + esc(scrub(pkg)) +
            "\",\"detail\":\"" + esc(scrub(detail)) + "\",\"version\":" + version +
            ",\"code\":" + code + ",\"device\":\"" + esc(device(ctx)) + "\"}"
        runCatching {
            val f = file(ctx)
            val prev = if (f.exists()) f.readLines() else emptyList()
            val keep = (prev + line).takeLast(MAX_LINES)
            f.writeText(keep.joinToString("\n") + "\n")
        }
    }

    fun pending(ctx: Context): List<String> = runCatching {
        val f = file(ctx); if (f.exists()) f.readLines().filter { it.isNotBlank() } else emptyList()
    }.getOrDefault(emptyList())

    /** 只清掉已成功上传的前 n 行；期间新增的行保留在队尾。 */
    fun ack(ctx: Context, n: Int) {
        runCatching {
            val f = file(ctx); if (!f.exists()) return
            val all = f.readLines()
            val rest = if (n >= all.size) emptyList() else all.drop(n)
            f.writeText(if (rest.isEmpty()) "" else rest.joinToString("\n") + "\n")
        }
    }

    fun tail(ctx: Context, n: Int = 12): String = runCatching {
        pending(ctx).takeLast(n).joinToString("\n")
    }.getOrDefault("")
}
