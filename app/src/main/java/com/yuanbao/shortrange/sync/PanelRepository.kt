package com.yuanbao.shortrange.sync

import android.content.Context
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import java.security.MessageDigest

/**
 * 系统面板仓库（ADR-0017）：拉我发布的 HTML，sha256 校验通过才交给 WebView。
 * 面板版本未变化时直接用本地缓存，离线也可显示。
 */
object PanelRepository {
    data class Result(val html: String?, val message: String, val code: Int)

    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun load(ctx: Context, store: SyncStore, force: Boolean = false): Result {
        val spec = store.snapshot()?.panel
        if (spec == null || spec.path.isBlank()) return Result(null, "系统尚未下发 HTML 面板", 0)
        if (!force && spec.version == store.panelVersion() && store.panelHtml().isNotBlank()) {
            return Result(store.panelHtml(), "面板缓存 v" + spec.version, 304)
        }
        return when (val r = RelayClient(store).fetchFile(spec.path)) {
            is RelayClient.FileResult.Ok -> {
                if (sha256(r.text) != spec.sha256.lowercase()) {
                    LogBook.append(ctx, "panel_reject", detail = "HTML sha256 不匹配，拒绝渲染", version = store.version())
                    Result(null, "叮——面板校验失败，已拒绝加载", 422)
                } else {
                    store.savePanelHtml(r.text, spec.version)
                    LogBook.append(ctx, "panel_load", detail = "面板 v" + spec.version + " 已校验加载", version = store.version(), code = 200)
                    Result(r.text, "面板 v" + spec.version + " 已校验加载", 200)
                }
            }
            is RelayClient.FileResult.Failure -> {
                LogBook.append(ctx, "panel_load", detail = "面板拉取失败：" + r.message, version = store.version(), code = r.code)
                val cached = store.panelHtml()
                if (cached.isNotBlank()) Result(cached, "拉取失败，显示上次已校验面板", r.code)
                else Result(null, "面板暂不可达：" + r.message, r.code)
            }
        }
    }
}
