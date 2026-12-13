package com.yuanbao.shortrange.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.TaskItem
import com.yuanbao.shortrange.engine.BackendManager
import com.yuanbao.shortrange.util.PermissionChecker

/**
 * UI 按 GitHub skill `dinoy-raj/material-3-expressive-skill` v0.2.0 的
 * 「map onto their theme」模式改版（ADR-0011）：不升级依赖，套用 M3E 行为准则。
 * Hub 模式：facts line → attention banner → 一个 hero → 分组卡片 → 单一 filled 按钮。
 * 状态齐全：loading / empty / error / offline / success；无分隔线、无彩色边条；token 化。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemScreen(store: SyncStore, onSync: () -> Unit, onOpenApps: () -> Unit, onOpenPermissions: () -> Unit) {
    val snap: Snapshot? = store.snapshot()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var accessibility by remember { mutableStateOf(PermissionChecker.accessibilityEnabled(ctx)) }
    LaunchedEffect(Unit) { accessibility = PermissionChecker.accessibilityEnabled(ctx) }
    val backend = BackendManager.select(
        deviceOwner = false, shizuku = false, accessibility = accessibility
    )
    val active = snap?.tasks?.filter { it.status == "issued" || it.status == "in_progress" }.orEmpty()

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(
                title = { Text("短距离系统", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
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
                Text(
                    "SYSTEM · ${if (snap == null) "OFFLINE" else "V${snap.version}"}",
                    style = SystemTokens.Eyebrow
                )
                Spacer(Modifier.height(SystemTokens.Space1))
                Text(
                    "同步码 ${store.lastSyncCode()} · 后端 ${BackendManager.label(backend)}",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant
                )
            }

            if (snap == null) {
                item { StateCard(eyebrow = "OFFLINE", title = "还没有收到系统状态",
                    body = "检查只读令牌与网络，然后点一次「立即同步」。离线期间受管应用保持锁定。",
                    containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface) }
            } else if (!accessibility) {
                item { StateCard(eyebrow = "ATTENTION", title = "守护尚未生效",
                    body = "无障碍服务未开启，拦截不会执行。去权限页把它打开。",
                    containerColor = SystemTokens.SurfaceHigh, onColor = SystemTokens.OnSurface) }
            } else if (active.isEmpty()) {
                item { StateCard(eyebrow = "EMPTY", title = "当前没有进行中的任务",
                    body = "系统发布任务后，这里会出现倒计时与证据要求。受管应用保持锁定。",
                    containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface) }
            } else {
                item { TaskHero(active.first()) }
                if (active.size > 1) {
                    item { Text("QUEUE · 后续任务 ${active.size - 1}", style = SystemTokens.Eyebrow) }
                    items(active.drop(1)) { t -> TaskRow(t) }
                }
            }

            snap?.reviews?.lastOrNull()?.let { r ->
                item {
                    val approved = r.result == "approved"
                    StateCard(
                        eyebrow = if (approved) "APPROVED" else "REJECTED",
                        title = if (approved) "验收通过" else "验收驳回",
                        body = "${r.taskId}：${r.reason}",
                        containerColor = if (approved) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                        onColor = if (approved) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface
                    )
                }
            }

            snap?.unlocks?.lastOrNull()?.let { u ->
                item { StateCard(eyebrow = "PENDING VERIFY", title = "解锁指令待验签",
                    body = "${u.id} 至 ${u.until}。阶段 3 接入 Ed25519 验签前一律不放行。",
                    containerColor = SystemTokens.SurfaceLow, onColor = SystemTokens.OnSurface) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    Button(onClick = onSync, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.height(48.dp)) { Text("立即同步") }
                    FilledTonalButton(onClick = onOpenPermissions, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("权限引导") }
                    OutlinedButton(onClick = onOpenApps, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("已装应用") }
                }
            }
            item {
                Text(
                    "锁策略 ${snap?.lockPolicy?.mode ?: "未知"} · 受管包 ${snap?.lockPolicy?.packages?.size ?: 0} 个 · ETag ${store.etag().take(12)}",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TaskHero(task: TaskItem) {
    val pulse by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f), label = "hero_pulse"
    )
    Card(
        shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.PrimaryContainer),
        modifier = Modifier.fillMaxWidth().scale(pulse)
    ) {
        Column(Modifier.padding(SystemTokens.Space6)) {
            Text("ACTIVE TASK", style = SystemTokens.Eyebrow, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(task.title, style = SystemTokens.HeroTitle, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space4))
            Text("截止 ${task.deadline.ifBlank { "未设定" }}", style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text("需要提交：${task.evidence.joinToString("、").ifBlank { "未指定" }}",
                style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space4))
            AssistChip(onClick = {}, label = { Text("状态 ${task.status}") },
                shape = SystemTokens.ShapeFull)
        }
    }
}

@Composable
private fun TaskRow(task: TaskItem) {
    Card(shape = SystemTokens.ShapeXl, colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text(task.title, style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
            Spacer(Modifier.height(SystemTokens.Space1))
            Text("截止 ${task.deadline.ifBlank { "未设定" }} · ${task.status}",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }
    }
}

@Composable
private fun StateCard(eyebrow: String, title: String, body: String,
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
