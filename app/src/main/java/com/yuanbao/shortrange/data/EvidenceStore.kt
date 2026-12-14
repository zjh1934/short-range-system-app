package com.yuanbao.shortrange.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * 截图证据落盘（ADR-0024）：系统任务 evidence 里写着 screenshot，之前只支持 text。
 * 选图后复制到 app 私有目录（不申请外部存储权限），提交 Worker 再 base64 上传中转仓。
 */
object EvidenceStore {
    private const val MAX_BYTES = 2 * 1024 * 1024   // GitHub Contents API 舒适区，超大图压缩交给系统相册

    fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "evidence").apply { mkdirs() }

    /** 返回私有文件名；失败返回 null，UI 如实提示。 */
    /** index 让一次提交的多张截图各占一个文件，不再互相覆盖（ADR-0033）。 */
    fun copyFrom(ctx: Context, uri: Uri, submissionId: String, index: Int = 0): String? = runCatching {
        val input = ctx.contentResolver.openInputStream(uri) ?: return null
        val bytes = input.use { it.readBytes() }
        if (bytes.isEmpty()) return null
        val name = submissionId + "-shot" + (if (index == 0) "" else index.toString()) + ".jpg"
        File(dir(ctx), name).writeBytes(if (bytes.size > MAX_BYTES) bytes.copyOf(MAX_BYTES) else bytes)
        name
    }.getOrNull()

    fun file(ctx: Context, name: String): File = File(dir(ctx), name)
    fun cleanup(ctx: Context, name: String) { runCatching { file(ctx, name).delete() } }
}
