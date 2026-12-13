package com.yuanbao.shortrange.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.HostState
import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.TaskItem
import com.yuanbao.shortrange.engine.Activation
import com.yuanbao.shortrange.engine.ActivationGate
import com.yuanbao.shortrange.engine.BackendManager
import com.yuanbao.shortrange.tts.SystemSpeaker
import com.yuanbao.shortrange.util.PermissionChecker

/**
 * 系统面板（ADR-0015 方向纠偏后的主界面）。
 * 一级信息层：宿主档案 → 系统公告 → 系统日志 → 奖惩结果；工程细节全部下沉到「终端诊断」。
 * 视觉仍遵循 M3E skill 的 token 化 / 单一 hero / 五态 / 48dp 胶囊按钮准则（ADR-0011）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemScreen(store: SyncStore, onSync: () -> Unit, onOpenApps: () -> Unit,
                 onOpenPermissions: () -> Unit, onBind: () -> Unit, onOpenPanel: () -> Unit,
                 onUploadLogs: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val speaker = remember { SystemSpeaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    val tick = rememberResumeTick()
    var poll by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val snap: Snapshot? = remember(tick, poll) { store.snapshot() }
    val perms = remember(tick, poll) { readPermissions(ctx) }
    val activation = remember(tick, poll) { store.activation() }
    val syncCode = remember(tick, poll) { store.lastSyncCode() }
    val syncDetail = remember(tick, poll) { store.lastSyncDetail() }
    val backend = BackendManager.select(deviceOwner = false, shizuku = false, accessibility = perms.accessibility)
    val active = snap?.tasks?.filter { it.status == "issued" || it.status == "in_progress" }.orEmpty()
    val host = snap?.system?.host ?: HostState()

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(
                title = { Text("系统面板", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page)
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3),
            contentPadding = PaddingValues(bottom = SystemTokens.Space12)
        ) {
            item {
                Text("SYSTEM PANEL · ${if (snap == null) "OFFLINE" else "V${snap.version}"} · ${ActivationGate.label(activation)}",
                    style = SystemTokens.Eyebrow)
                Spacer(Modifier.height(SystemTokens.Space1))
                HostStatusBar(host)
            }

            // ADR-0016：未绑定/名单未确认时先给明确状态与下一步，绝不静默
            if (activation != Activation.ACTIVE) {
                item {
                    StateCard(eyebrow = activation.name,
                        title = if (activation == Activation.NOT_BOUND) "叮——系统终端尚未绑定" else "叮——名单尚未确认",
                        body = ActivationGate.hint(activation),
                        containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface)
                }
            }

            item { PermissionStatusRow(perms) }

            item {
                val hand = snap?.hand
                Card(shape = SystemTokens.ShapeXl,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text("HAND · 系统之手", style = SystemTokens.Eyebrow)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text("放行规则 ${hand?.rules?.size ?: 0} 条 · 默认 ${hand?.default ?: "allow"}",
                            style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurface)
                        Text("面板 v${snap?.panel?.version ?: 0} · 日志 ${if (store.hasLogToken()) "已配置上传" else "仅本地记录"}",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    }
                }
            }

            item {
                Card(shape = SystemTokens.ShapeXl,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text("SYNC RESULT · $syncCode", style = SystemTokens.Eyebrow)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text(syncDetail.ifBlank { SystemCopy.syncResult(0) },
                            style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurface)
                    }
                }
            }

            if (snap == null) {
                item { StateCard(eyebrow = "OFFLINE", title = "系统指令暂不可达",
                    body = SystemCopy.offline().removePrefix(SystemCopy.DING) + " 点「接收系统指令」重试。",
                    containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface) }
            } else if (!perms.accessibility) {
                item { StateCard(eyebrow = "ATTENTION", title = "终端尚未激活",
                    body = "宿主，执行端权限未开启，封禁不会生效。去权限引导把它打开——这是主线任务 task-001 的验收项。",
                    containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface) }
            } else if (active.isEmpty()) {
                item { StateCard(eyebrow = "EMPTY", title = "暂无进行中的系统公告",
                    body = "系统发布任务后，这里会出现主线/支线/日常公告、时限、惩罚与奖励预告。封禁维持。",
                    containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface) }
            } else {
                item { SystemAnnouncement(active.first(), speaker) }
                if (active.size > 1) {
                    item { Text("TASK QUEUE · 后续公告 ${active.size - 1}", style = SystemTokens.Eyebrow) }
                    items(active.drop(1)) { t -> TaskRow(t) }
                }
            }

            snap?.system?.broadcast?.lastOrNull()?.let { b ->
                item { Text("SYSTEM LOG · ${b.text}", style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
            }

            snap?.reviews?.lastOrNull()?.let { r ->
                item {
                    val approved = r.result == "approved"
                    StateCard(
                        eyebrow = if (approved) "APPROVED" else "REJECTED",
                        title = if (approved) "叮——验收通过" else "叮——验收驳回",
                        body = "${r.taskId}：${r.reason}",
                        containerColor = if (approved) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                        onColor = if (approved) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface
                    )
                }
            }

            snap?.unlocks?.lastOrNull()?.let { u ->
                item { StateCard(eyebrow = "PENDING VERIFY", title = "解封指令待验签",
                    body = "${u.id} 至 ${u.until}。验签不通过一律不放行。",
                    containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    Button(onClick = onBind, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.height(48.dp)) { Text("绑定系统令牌") }
                    Button(onClick = onSync, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.height(48.dp)) { Text("接收系统指令") }
                    FilledTonalButton(onClick = onOpenPermissions, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("权限引导") }
                    OutlinedButton(onClick = onOpenApps, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("应用清单") }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    FilledTonalButton(onClick = onOpenPanel, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("系统面板 HTML") }
                    FilledTonalButton(onClick = onUploadLogs, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("上传日志") }
                }
            }

            // 次级：工程细节不进入宿主一级信息层（docs/系统设定.md 第 7 节）
            item {
                Card(shape = SystemTokens.ShapeXl,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text("TERMINAL DIAGNOSTICS", style = SystemTokens.Eyebrow)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text("同步码 ${store.lastSyncCode()} · 后端 ${BackendManager.label(backend)}",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        Text("锁策略 ${snap?.lockPolicy?.mode ?: "未知"} · 受管包 ${snap?.lockPolicy?.packages?.size ?: 0} 个 · ETag ${store.etag().take(12)}",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun HostStatusBar(host: HostState) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("HOST PROFILE", style = SystemTokens.Eyebrow)
            Spacer(Modifier.height(SystemTokens.Space2))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${host.codename} · Lv.${host.level}", style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                Text(host.title, style = MaterialTheme.typography.titleMedium, color = SystemTokens.Primary)
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            LinearProgressIndicator(
                progress = { (host.xp.toFloat() / host.xpToNext.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = SystemTokens.Primary,
                trackColor = SystemTokens.SurfaceHigh
            )
            Spacer(Modifier.height(SystemTokens.Space2))
            Text("XP ${host.xp}/${host.xpToNext} · 连续完成 ${host.streak} · 累计通过 ${host.approvedTotal}",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }
    }
}

/** 系统公告大卡：单一 hero，含难度/时限/证据/惩罚预告/奖励预告/XP/重播。 */
@Composable
private fun SystemAnnouncement(task: TaskItem, speaker: SystemSpeaker) {
    val pulse by animateFloatAsState(targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f), label = "hero_pulse")
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.PrimaryContainer),
        modifier = Modifier.fillMaxWidth().scale(pulse)) {
        Column(Modifier.padding(SystemTokens.Space6)) {
            Text("${SystemCopy.typeLabel(task.type).uppercase()} TASK · ${task.id} · ${SystemCopy.difficultyLabel(task.difficulty)}",
                style = SystemTokens.Eyebrow, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(task.title, style = SystemTokens.HeroTitle, color = SystemTokens.OnPrimaryContainer)
            if (task.narrative.isNotBlank()) {
                Spacer(Modifier.height(SystemTokens.Space3))
                Text(task.narrative, style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            }
            Spacer(Modifier.height(SystemTokens.Space4))
            Text("截止 ${task.deadline.ifBlank { "系统另行通知" }}", style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            Text("证据：${task.evidence.joinToString("、").ifBlank { "未指定" }}",
                style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            task.penalty?.text?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("失败惩罚：$it", style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            }
            task.reward?.text?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("成功奖励：$it", style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            }
            Spacer(Modifier.height(SystemTokens.Space4))
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                AssistChip(onClick = {}, label = { Text("+${task.xp} XP") }, shape = SystemTokens.ShapeFull)
                AssistChip(onClick = { speaker.announce(SystemCopy.announce(task)) },
                    label = { Text("重播系统播报") }, shape = SystemTokens.ShapeFull)
            }
        }
    }
}

@Composable
private fun TaskRow(task: TaskItem) {
    Card(shape = SystemTokens.ShapeXl, colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("${SystemCopy.typeLabel(task.type)} · ${task.title}", style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
            Spacer(Modifier.height(SystemTokens.Space1))
            Text("截止 ${task.deadline.ifBlank { "未设定" }} · ${task.status} · ${SystemCopy.difficultyLabel(task.difficulty)}",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }
    }
}

@Composable
fun StateCard(eyebrow: String, title: String, body: String,
                      containerColor: androidx.compose.ui.graphics.Color,
                      onColor: androidx.compose.ui.graphics.Color) {
    Card(shape = SystemTokens.ShapeXl, colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space6)) {
            Text(eyebrow, style = SystemTokens.Eyebrow, color = onColor)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = onColor)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = onColor)
        }
    }
}
