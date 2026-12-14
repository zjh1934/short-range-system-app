package com.yuanbao.shortrange.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.EvidenceStore
import com.yuanbao.shortrange.data.SubmissionOutbox
import com.yuanbao.shortrange.data.UsageEvidence
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SubmissionWorker
import kotlinx.coroutines.delay

/**
 * 验收提交页（原生 Compose，ADR-0022 通道 B）。
 * HTML 面板里的「提交验收材料」按钮通过 JS 桥拉起本页；证据上传由 Kotlin Worker 完成，
 * 不是网页表单：这就是「发布内容用 HTML、功能实现用原生」的分工。
 * 布局沿用 ADR-0021：可滚动内容 + 固定底栏主按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmissionScreen(store: SyncStore, taskId: String, onBack: () -> Unit,
                     onMessage: (String) -> Unit, onSync: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var shotName by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = EvidenceStore.copyFrom(ctx, uri, "draft")
            if (name == null) onMessage("叮——截图读取失败，换一张试试")
            else { shotName = name; onMessage("叮——截图已加入本次验收材料") }
        }
    }
    val usage = remember(tick, poll) { UsageEvidence.today(ctx) }
    val tick = rememberResumeTick()
    var poll by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val tasks = remember(tick, poll) { store.snapshot()?.tasks.orEmpty() }
    val task = tasks.firstOrNull { it.id == taskId }
        ?: tasks.firstOrNull { it.status == "issued" || it.status == "in_progress" }
    val tid = task?.id ?: taskId
    val reviews = remember(tick, poll) { store.snapshot()?.reviews.orEmpty() }
    val review = reviews.lastOrNull { it.taskId == tid }
    val perms = remember(tick, poll) { readPermissions(ctx) }
    val pending = remember(tick, poll) { SubmissionOutbox.pendingFor(ctx, tid) }
    val done = remember(tick, poll) { SubmissionOutbox.doneCount(ctx) }
    val version = remember(tick, poll) { store.version() }
    val deadline = task?.deadline ?: ""

    Scaffold(containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("验收提交", fontWeight = FontWeight.Bold,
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
                    val id = SubmissionOutbox.enqueue(ctx, tid, t)
                    if (shotName.isNotBlank()) {
                        val finalShot = id + "-shot.jpg"
                        runCatching { EvidenceStore.file(ctx, shotName).renameTo(EvidenceStore.file(ctx, finalShot)) }
                        SubmissionOutbox.attachShot(ctx, id, finalShot)
                    }
                    shotName = ""
                    SubmissionWorker.enqueue(ctx)
                    text = ""
                    onMessage("叮——验收材料已进入提交队列（" + id + "），正在上传中转仓。")
                }, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(44.dp)) { Text("提交验收材料") }
                TextButton(onClick = { onSync(); onMessage("叮——正在接收系统裁决。") },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("接收系统指令，查看裁决", color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.PrimaryContainer),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("SUBMISSION · " + tid, style = SystemTokens.Eyebrow,
                        color = SystemTokens.OnPrimaryContainer)
                    Text(task?.title ?: "系统任务", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = SystemTokens.OnPrimaryContainer)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("证据要求：" + (task?.evidence?.joinToString("、").ifNullOrBlank { "文字说明" }),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnPrimaryContainer)
                    if (deadline.isNotBlank()) {
                        Text("截止 " + deadline, style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnPrimaryContainer)
                    }
                }
            }
            OutlinedTextField(value = text, onValueChange = { text = it },
                label = { Text("写下你做了什么、结果如何") },
                minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                shape = SystemTokens.ShapeMd,
                supportingText = { Text("系统逐条对照证据要求审核，驳回会给出可执行的重交指引。") })
            Card(shape = SystemTokens.ShapeMd,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space3)) {
                    Text("SCREENSHOT · 截图证据", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text(if (shotName.isBlank()) "没选截图。任务要求 screenshot / text，选一张系统设置页会更稳。"
                         else "已选 1 张截图，提交时一起上传到中转仓。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        FilledTonalButton(onClick = { picker.launch("image/*") },
                            shape = SystemTokens.ShapeFull) { Text("添加截图") }
                        if (shotName.isNotBlank()) OutlinedButton(onClick = {
                            EvidenceStore.cleanup(ctx, shotName); shotName = ""
                        }, shape = SystemTokens.ShapeFull) { Text("移除") }
                    }
                }
            }
            Card(shape = SystemTokens.ShapeMd,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space3)) {
                    Text("机器附证（自动附带）", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("权限 " + perms.grantedCount + "/4 · 快照 V" + version
                        + " · 设备 " + store.deviceHash().take(8).ifBlank { "未生成" },
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("今日前台总时长 " + UsageEvidence.human(usage.totalForegroundMs)
                        + " · 统计到 " + usage.apps.size + " 个应用"
                        + if (usage.available) "" else "（用量权限未开，附证为 0）",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("附证不能替代你写的具体材料；单调时钟防改时间。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
            Card(shape = SystemTokens.ShapeMd,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space3)) {
                    Text("提交状态", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("队列中 " + pending + " 份 · 累计已上传 " + done + " 份",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurface)
                    Text("上传成功后材料落在中转仓 submissions/，由系统审核；同一份只出一次结论。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
            if (review != null) {
                val ok = review.result == "approved"
                StateCard(eyebrow = if (ok) "APPROVED" else "REJECTED",
                    title = if (ok) "叮——验收通过" else "叮——验收驳回",
                    body = review.reason,
                    containerColor = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                    onColor = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)
            }
        }
    }
}

private fun String?.ifNullOrBlank(fallback: () -> String): String =
    if (isNullOrBlank()) fallback() else this
