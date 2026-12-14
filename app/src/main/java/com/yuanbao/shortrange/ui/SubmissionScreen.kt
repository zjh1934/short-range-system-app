package com.yuanbao.shortrange.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yuanbao.shortrange.data.EvidenceStore
import com.yuanbao.shortrange.data.SubmissionOutbox
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UsageEvidence
import com.yuanbao.shortrange.sync.SubmissionWorker

/**
 * 验收提交页（ADR-0033 重做）：官方 `GetMultipleContents` 一次选多张，
 * 每张都有缩略图预览与右上角 × 移除，点缩略图放大看；提交时逐张独立上传。
 *
 * 之前是 GetContent 单张 + 一个「移除」文字按钮，既看不到选了什么、又不能多选，
 * 也不像能用的提交页。固定底栏主按钮 + 可滚动内容，避免控件掉到屏外。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmissionScreen(store: SyncStore, taskId: String, onBack: () -> Unit,
                     onMessage: (String) -> Unit, onSync: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    // 私有文件名 → 缩略图；先落盘再展示，预览用的是本地真实文件
    var shots by remember { mutableStateOf(emptyList<String>()) }
    var preview by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val refresh = rememberAppRefresh()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        var added = 0
        val next = shots.toMutableList()
        uris.forEach { uri ->
            val n = EvidenceStore.copyFrom(ctx, uri, "draft-" + System.currentTimeMillis(), next.size + added)
            if (n != null) { next += n; added++ }
        }
        shots = next
        onMessage(if (added == 0) "叮——截图读取失败，换一张试试" else "叮——已加入 " + added + " 张截图")
    }

    val usage = remember(refresh) { UsageEvidence.today(ctx) }
    val tasks = remember(refresh) { store.snapshot()?.tasks.orEmpty() }
    val task = tasks.firstOrNull { it.id == taskId }
        ?: tasks.firstOrNull { it.status == "issued" || it.status == "in_progress" }
    val tid = task?.id ?: taskId
    val reviews = remember(refresh) { store.snapshot()?.reviews.orEmpty() }
    val review = reviews.lastOrNull { it.taskId == tid }
    val perms = remember(refresh) { readPermissions(ctx) }
    val pending = remember(refresh) { SubmissionOutbox.pendingFor(ctx, tid) }
    val done = remember(refresh) { SubmissionOutbox.doneCount(ctx) }
    val version = remember(refresh) { store.version() }
    val deadline = task?.deadline ?: ""

    Scaffold(containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("提交验收", fontWeight = FontWeight.Bold,
                color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(SystemTokens.Page)
                .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space2)) {
                Button(onClick = {
                    val t = text.trim()
                    if (t.length < 8) {
                        onMessage("叮——请写下具体证据：做了哪几项、结果如何。系统不接受「做完了」。")
                        return@Button
                    }
                    if (submitting) return@Button
                    submitting = true
                    val id = SubmissionOutbox.enqueue(ctx, tid, t)
                    val names = shots.mapIndexed { i, draft ->
                        val final = id + "-shot" + (if (i == 0) "" else i.toString()) + ".jpg"
                        runCatching { EvidenceStore.file(ctx, draft).renameTo(EvidenceStore.file(ctx, final)) }
                        final
                    }
                    SubmissionOutbox.attachShots(ctx, id, names)
                    SubmissionWorker.enqueue(ctx)
                    shots = emptyList(); text = ""
                    submitting = false
                    onMessage("叮——验收材料已进入队列（" + names.size + " 张截图），正在上传中转仓。")
                }, enabled = !submitting, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(if (submitting) "正在提交…" else "提交验收材料")
                }
                TextButton(onClick = { onSync(); onMessage("叮——正在接收系统裁决。") },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("接收系统指令，查看裁决", color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {

            // 任务摘要：一行 eyebrow + 标题 + 证据要求，不堆卡片
            Text("验收提交 · " + tid, style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
            Text(task?.title ?: "系统任务", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Text("证据要求：" + (task?.evidence?.joinToString("、").ifNullOrBlank { "文字说明" })
                + if (deadline.isNotBlank()) " · 截止 " + deadline else "",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            OutlinedTextField(value = text, onValueChange = { text = it },
                label = { Text("写下你做了什么、结果如何") },
                minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth(),
                shape = SystemTokens.ShapeMd,
                supportingText = { Text("系统逐条对照证据要求审核，驳回会给出重交指引。") })

            // 截图证据：多选 + 缩略图预览 + 逐张叉掉
            Text("截图证据", style = SystemTokens.Eyebrow)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                items(shots, key = { it }) { name ->
                    ShotThumb(name = name, onOpen = { preview = name },
                        onRemove = {
                            EvidenceStore.cleanup(ctx, name)
                            shots = shots - name
                            onMessage("叮——已移除一张截图")
                        })
                }
                item {
                    OutlinedCard(shape = SystemTokens.ShapeMd,
                        modifier = Modifier.size(88.dp).clickable { picker.launch("image/*") }) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Add, null, tint = SystemTokens.Primary)
                                Text("添加截图", style = MaterialTheme.typography.bodySmall,
                                    color = SystemTokens.Primary)
                            }
                        }
                    }
                }
            }
            Text(if (shots.isEmpty()) "可一次选多张，选完能逐张点开看、点 × 去掉。"
                 else "已选 " + shots.size + " 张 · 点缩略图放大，点 × 移除",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            // 附证与提交状态：两行小字，不占卡
            Text("机器附证：权限 " + perms.grantedCount + "/4 · 快照 V" + version
                + " · 今日前台 " + UsageEvidence.human(usage.totalForegroundMs),
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            Text("队列中 " + pending + " 份 · 累计已上传 " + done + " 份",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            if (review != null) {
                val ok = review.result == "approved"
                StateCard(eyebrow = if (ok) "系统裁决 · 通过" else "系统裁决 · 驳回",
                    title = if (ok) "叮——验收通过" else "叮——验收驳回",
                    body = review.reason,
                    containerColor = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                    onColor = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)
            }
        }
    }

    if (preview != null) {
        Dialog(onDismissRequest = { preview = null }) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(SystemTokens.SurfaceHigh).padding(SystemTokens.Space2),
                contentAlignment = Alignment.Center) {
                val bmp = remember(preview) {
                    runCatching { BitmapFactory.decodeFile(EvidenceStore.file(ctx, preview!!).absolutePath) }.getOrNull()
                }
                if (bmp != null) Image(bitmap = bmp.asImageBitmap(), "截图预览",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    contentScale = ContentScale.Fit)
                else Text("预览加载失败", color = SystemTokens.OnSurface)
                IconButton(onClick = { preview = null },
                    modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Filled.Close, "关闭预览", tint = SystemTokens.OnSurface)
                }
            }
        }
    }
}

@Composable
private fun ShotThumb(name: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    val ctx = LocalContext.current
    Box(Modifier.size(88.dp)) {
        OutlinedCard(shape = SystemTokens.ShapeMd,
            modifier = Modifier.fillMaxSize().clickable(onClick = onOpen)) {
            val bmp = remember(name) {
                runCatching { BitmapFactory.decodeFile(EvidenceStore.file(ctx, name).absolutePath) }.getOrNull()
            }
            if (bmp != null) Image(bitmap = bmp.asImageBitmap(), "截图",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("无法预览", style = MaterialTheme.typography.bodySmall)
            }
        }
        // 叉掉：48dp 触控区放在右上角，压在缩略图上
        FilledIconButton(onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd).size(32.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = SystemTokens.Error, contentColor = SystemTokens.OnError)) {
            Icon(Icons.Filled.Close, "移除这张截图", modifier = Modifier.size(16.dp))
        }
    }
}

private fun String?.ifNullOrBlank(fallback: () -> String): String =
    if (isNullOrBlank()) fallback() else this
