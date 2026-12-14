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
 * 系统面板（ADR-0020 重做）：一级信息层只留「宿主档案 → 当前该做的一步 → 任务公告 → 奖惩」。
 * 同步码 / ETag / 后端 / 锁策略全部收进默认折叠的「终端诊断」；错态按类型给可点 CTA；
 * 按钮两列等权不溢出。视觉沿用 M3E skill 的 token 化 / 单一 hero / 48dp 胶囊（ADR-0011）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemScreen(store: SyncStore, onSync: () -> Unit, onOpenApps: () -> Unit,
                 onOpenPermissions: () -> Unit, onBind: () -> Unit, onOpenPanel: () -> Unit,
                 onUploadLogs: () -> Unit, onSetup: () -> Unit, onSubmit: () -> Unit,
                 onMessage: (String) -> Unit) {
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
    var diagnostics by remember { mutableStateOf(false) }

    Scaffold(containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(
                title = { Text("系统面板", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        LazyColumn(modifier = Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3),
            contentPadding = PaddingValues(bottom = SystemTokens.Space12)) {

            item {
                Text("SYSTEM PANEL · " + ActivationGate.label(activation), style = SystemTokens.Eyebrow)
                Spacer(Modifier.height(SystemTokens.Space1))
                HostStatusBar(host)
            }

            // 当前该做的一步：单一主 CTA，直接把宿主送到能解决的地方
            val action = SystemCopy.syncAction(syncCode)
            if (!store.setupDone() || store.setupSkipped()) {
                item {
                    ActionCard(eyebrow = "NEXT STEP", title = "完成系统绑定",
                        body = "三步就好：填只读钥匙、开执行端权限、接收第一条指令。完成前不会封禁任何应用。",
                        button = SystemCopy.continueSetup(), primary = true, onClick = onSetup)
                }
            } else if (action == SystemCopy.tokenHint()) {
                item {
                    ActionCard(eyebrow = "ATTENTION", title = "令牌没通过验证",
                        body = syncDetail.ifBlank { SystemCopy.syncResult(syncCode) } + " 其余设置不用重来。",
                        button = SystemCopy.tokenHint(), primary = true, onClick = onBind)
                }
            } else if (action == SystemCopy.retryHint()) {
                item {
                    ActionCard(eyebrow = "ATTENTION", title = "暂时连不上系统",
                        body = syncDetail.ifBlank { SystemCopy.syncResult(syncCode) },
                        button = SystemCopy.retryHint(), primary = true, onClick = onSync)
                }
            } else if (perms.grantedCount < 4) {
                item {
                    ActionCard(eyebrow = "NEXT STEP", title = "执行端还差 " + (4 - perms.grantedCount) + " 项权限",
                        body = "开启前会告诉你为什么需要。系统不会封禁任何应用，直到你确认受管名单。",
                        button = "去开启权限", primary = true, onClick = onOpenPermissions)
                }
            }

            item { PermissionStatusRow(perms) }

            // 任务公告：系统发布什么，宿主先看到什么
            if (active.isEmpty()) {
                item {
                    StateCard(eyebrow = "EMPTY", title = "暂无进行中的任务公告",
                        body = if (snap == null) SystemCopy.offline().removePrefix(SystemCopy.DING)
                               else "系统发布任务后，这里会出现主线 / 支线 / 日常公告、时限、证据要求与奖惩预告。",
                        containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface)
                }
            } else {
                item { SystemAnnouncement(active.first(), speaker) }
                if (active.size > 1) {
                    item { Text("后续公告 " + (active.size - 1), style = SystemTokens.Eyebrow) }
                    items(active.drop(1)) { t -> TaskRow(t) }
                }
            }

            snap?.system?.broadcast?.lastOrNull()?.let { b ->
                item { Text("系统日志 · " + b.text, style = MaterialTheme.typography.bodySmall,
                    color = SystemTokens.OnSurfaceVariant) }
            }

            snap?.reviews?.lastOrNull()?.let { r ->
                item {
                    val approved = r.result == "approved"
                    StateCard(eyebrow = if (approved) "APPROVED" else "REJECTED",
                        title = if (approved) "叮——验收通过" else "叮——验收驳回",
                        body = r.taskId + "：" + r.reason,
                        containerColor = if (approved) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                        onColor = if (approved) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)
                }
            }

            snap?.unlocks?.lastOrNull()?.let { u ->
                item { StateCard(eyebrow = "PENDING VERIFY", title = "解封指令待验签",
                    body = u.id + " 至 " + u.until + "。验签不通过一律不放行。",
                    containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface) }
            }

            // 两列等权，杜绝真机上 4 按钮挤成小灰块
            item {
                Column(verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    // 验收提交是核心循环里的宿主动作，给唯一主色按钮（ADR-0022）
                    Button(onClick = onSubmit, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                            contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("提交验收材料") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        FilledTonalButton(onClick = onOpenPanel, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("系统面板 HTML", maxLines = 1) }
                        FilledTonalButton(onClick = onSync, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("接收系统指令", maxLines = 1) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        FilledTonalButton(onClick = onBind, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("更换令牌", maxLines = 1) }
                        FilledTonalButton(onClick = onUploadLogs, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("上传日志", maxLines = 1) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        OutlinedButton(onClick = onOpenPermissions, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("权限引导", maxLines = 1) }
                        OutlinedButton(onClick = onOpenApps, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.weight(1f).height(48.dp)) { Text("应用清单", maxLines = 1) }
                    }
                }
            }

            // 工程细节默认折叠，不进入宿主一级信息层
            item {
                Card(shape = SystemTokens.ShapeXl,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        TextButton(onClick = { diagnostics = !diagnostics }) {
                            Text(if (diagnostics) "▾ 终端诊断" else "▸ 终端诊断（点开看工程细节）",
                                color = SystemTokens.OnSurfaceVariant)
                        }
                        if (diagnostics) {
                            Text("同步码 " + syncCode + " · " + syncDetail,
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                            Text("后端 " + BackendManager.label(backend) + " · 快照 V" + (snap?.version ?: 0),
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                            Text("锁策略 " + (snap?.lockPolicy?.mode ?: "未知") + " · 受管包 "
                                + (snap?.lockPolicy?.packages?.size ?: 0) + " 个 · 放行规则 "
                                + (snap?.hand?.rules?.size ?: 0) + " 条 · 面板 v" + (snap?.panel?.version ?: 0),
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                            Text("ETag " + store.etag().take(12),
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** 当前该做的一步：一句人话 + 一个明确按钮（2026 空态/错误态 CTA 规范）。 */
@Composable
private fun ActionCard(eyebrow: String, title: String, body: String,
                       button: String, primary: Boolean, onClick: () -> Unit) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceHigh),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space6)) {
            Text(eyebrow, style = SystemTokens.Eyebrow, color = SystemTokens.OnSurfaceVariant)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(title, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurfaceVariant)
            Spacer(Modifier.height(SystemTokens.Space4))
            if (primary) {
                Button(onClick = onClick, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(button) }
            } else {
                FilledTonalButton(onClick = onClick, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(button) }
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
                Text(host.codename + " · Lv." + host.level,
                    style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                Text(host.title, style = MaterialTheme.typography.titleMedium, color = SystemTokens.Primary)
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            LinearProgressIndicator(
                progress = { (host.xp.toFloat() / host.xpToNext.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(), color = SystemTokens.Primary,
                trackColor = SystemTokens.SurfaceHigh)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text("XP " + host.xp + "/" + host.xpToNext + " · 连续完成 " + host.streak
                + " · 累计通过 " + host.approvedTotal,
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
            Text(SystemCopy.typeLabel(task.type).uppercase() + " TASK · " + task.id + " · "
                + SystemCopy.difficultyLabel(task.difficulty),
                style = SystemTokens.Eyebrow, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(task.title, style = SystemTokens.HeroTitle, color = SystemTokens.OnPrimaryContainer)
            if (task.narrative.isNotBlank()) {
                Spacer(Modifier.height(SystemTokens.Space3))
                Text(task.narrative, style = MaterialTheme.typography.bodyMedium,
                    color = SystemTokens.OnPrimaryContainer)
            }
            Spacer(Modifier.height(SystemTokens.Space4))
            Text("截止 " + task.deadline.ifBlank { "系统另行通知" },
                style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            Text("证据：" + task.evidence.joinToString("、").ifBlank { "未指定" },
                style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            task.penalty?.text?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("失败惩罚：" + it, style = MaterialTheme.typography.bodyMedium,
                    color = SystemTokens.OnPrimaryContainer)
            }
            task.reward?.text?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("成功奖励：" + it, style = MaterialTheme.typography.bodyMedium,
                    color = SystemTokens.OnPrimaryContainer)
            }
            Spacer(Modifier.height(SystemTokens.Space4))
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                AssistChip(onClick = {}, label = { Text("+" + task.xp + " XP") }, shape = SystemTokens.ShapeFull)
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
            Text(SystemCopy.typeLabel(task.type) + " · " + task.title,
                style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
            Spacer(Modifier.height(SystemTokens.Space1))
            Text("截止 " + task.deadline.ifBlank { "未设定" } + " · "
                + SystemCopy.difficultyLabel(task.difficulty),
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
            Text(title, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = onColor)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = onColor)
        }
    }
}
