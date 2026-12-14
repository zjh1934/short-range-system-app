package com.yuanbao.shortrange.data

import android.graphics.Bitmap
import com.yuanbao.shortrange.apps.InstalledApp
import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * 应用清单回传载荷（纯 Kotlin + Android Bitmap，不依赖 org.json）：
 * 系统侧从沙盒读这份清单，自己决定要管哪些应用，宿主不需要勾任何东西。
 */
object InventoryPayload {
    fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", "\\n").replace("\r", "\\r")

    fun iconPng(icon: Bitmap?): String = runCatching {
        val b = icon ?: return ""
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, out)
        Base64.getEncoder().encodeToString(out.toByteArray())
    }.getOrDefault("")

    data class Item(
        val pkg: String, val label: String, val icon: Bitmap?,
        val system: Boolean, val firstInstallTime: Long, val lastUpdateTime: Long,
        val foregroundMs: Long
    )

    fun build(device: String, submittedAt: String, stateVersion: Int,
              items: List<Item>): String {
        val apps = items.joinToString(",") { a ->
            "{\"pkg\":\"" + esc(a.pkg) + "\",\"label\":\"" + esc(a.label) +
                "\",\"icon_png\":\"" + iconPng(a.icon) +
                "\",\"system\":" + a.system +
                ",\"first_install\":" + a.firstInstallTime +
                ",\"last_update\":" + a.lastUpdateTime +
                ",\"foreground_ms\":" + a.foregroundMs + "}"
        }
        return "{\"schema\":\"inventory-v1\",\"device\":\"" + esc(device) +
            "\",\"submitted_at\":\"" + esc(submittedAt) +
            "\",\"state_version\":" + stateVersion +
            ",\"count\":" + items.size + ",\"apps\":[" + apps + "]}"
    }

    fun from(a: InstalledApp, fg: Long): Item =
        Item(a.packageName, a.label, a.icon, a.system, a.firstInstallTime, a.lastUpdateTime, fg)
}
