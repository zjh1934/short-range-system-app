package com.yuanbao.shortrange.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 今日（ADR-0029）：软件只管「哪个软件能用多久」——放行状态 + 唯一主按钮「兑换密钥」。
 * 任务发布与任务验收都在对话窗口：证据发给系统，系统发回密钥，这里把密钥换成放行时长。
 * 任务卡只作公告展示，不再提供验收按钮（避免把职责抢回 APP，也避免假按钮）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(store: SyncStore, onRedeem: () -> Unit, onFeed: () -> Unit,
                onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val refresh = rememberAppRefresh()
    val snap = remember(refresh) { store.snapshot() }
    val perms = remember(refresh) { readPermissions(ctx) }
    val host = snap?.system?.host
    val task = snap?.tasks?.firstOrNull { it.status == "issued" || it.status == "in_progress" }
    val review = snap?.reviews?.lastOrNull()
    val windows = remember(refresh) {
        val now = System.currentTimeMillis()
        store.unlockWindows().filterValues { it > now }
    }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var taskOpen by remember { mutableStateOf(false) }
    var logOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        Text("今日", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = SystemTokens.OnSurface)
        Text("界限 · 宿主 Lv." + (host?.level ?: 1) + " " + (host?.title ?: "未激活"),
            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        Spacer(Modifier.height(SystemTokens.Space1))

        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("终端状态", style = SystemTokens.Eyebrow)
                    Text("执行端权限 " + perms.grantedCount + "/4",
                        style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                }
                InfoBadge(if (perms.grantedCount == 4) "已就绪" else "待配置",
                    if (perms.grantedCount == 4) SystemTokens.Positive else SystemTokens.OnSurfaceVariant)
            }
        }

        // 软件真正管住的东西：哪些应用现在能开、到几点
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Column(Modifier.padding(SystemTokens.Space4),
                verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Text("当前放行", style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                if (windows.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.VpnKey, null, tint = SystemTokens.OnSurfaceVariant,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(SystemTokens.Space2))
                        Text("现在没有放行中的应用", style = MaterialTheme.typography.bodyMedium,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                    Text("受管应用保持封禁。拿到密钥后在这里兑换。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                } else {
                    windows.entries.sortedBy { it.key }.forEach { (pkg, until) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)) {
                                Surface(shape = SystemTokens.ShapeFull, color = SystemTokens.Positive,
                                    modifier = Modifier.size(8.dp)) { }
                                Spacer(Modifier.width(SystemTokens.Space2))
                                Text(pkg.substringAfterLast('.').ifBlank { pkg },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SystemTokens.OnSurface, maxLines = 1)
                            }
                            InfoBadge("到 " + fmt.format(Date(until)), SystemTokens.Positive)
                        }
                    }
                }
            }
        }

        if (task == null) {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("当前任务", style = SystemTokens.Eyebrow)
                    Text("暂无进行中的任务", style = MaterialTheme.typography.titleMedium,
                        color = SystemTokens.OnSurface)
                    Text("任务在对话窗口发布，这里只显示公告。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
        } else {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Column {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(SystemTokens.Primary))
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text(SystemCopy.typeLabel(task.type) + "任务 · " + task.id,
                            style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                        Text(task.title, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text("任务发布与验收都在对话窗口。把证据发给我，我给你密钥。",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                            InfoBadge("截止 " + task.deadline.take(16))
                            InfoBadge("+" + task.xp + " XP")
                        }
                        TextButton(onClick = { taskOpen = !taskOpen }, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (taskOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    if (taskOpen) "收起" else "展开", tint = SystemTokens.Primary)
                                Text(if (taskOpen) "收起详情" else "任务详情",
                                    color = SystemTokens.Primary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (taskOpen) {
                            Text("证据：" + task.evidence.joinToString("、"),
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                            Text(task.narrative, style = MaterialTheme.typography.bodySmall,
                                color = SystemTokens.OnSurfaceVariant)
                            task.penalty?.text?.let { Text("失败：" + it,
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                            task.reward?.text?.let { Text("奖励：" + it,
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                        }
                    }
                }
            }
        }

        // 一屏唯一主按钮：把对话里拿到的密钥换成放行时长
        Button(onClick = onRedeem, shape = SystemTokens.ShapeFull,
            colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                contentColor = SystemTokens.OnPrimary),
            modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("兑换密钥") }

        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column(Modifier.padding(horizontal = SystemTokens.Space4)) {
                TextButton(onClick = { logOpen = !logOpen }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (logOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            if (logOpen) "收起" else "展开", tint = SystemTokens.OnSurfaceVariant)
                        Text("最近裁决与系统日志", color = SystemTokens.OnSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (logOpen) {
                    Text(review?.let { it.taskId + "：" + it.reason } ?: "暂无裁决",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    snap?.system?.broadcast?.lastOrNull()?.let { Text(it.text,
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                }
            }
        }

        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("看系统发布的内容", style = MaterialTheme.typography.bodyMedium,
                    color = SystemTokens.OnSurface)
                TextButton(onClick = onFeed) { Text("去动态", color = SystemTokens.Primary) }
            }
        }
    }
}
