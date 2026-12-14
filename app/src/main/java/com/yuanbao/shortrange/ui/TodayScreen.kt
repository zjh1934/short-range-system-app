package com.yuanbao.shortrange.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import kotlinx.coroutines.delay

/** 今日：单一主任务 + 状态 + 折叠详情 + 一个主按钮。信息分层，不再堆按钮。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(store: SyncStore, onSubmit: () -> Unit, onFeed: () -> Unit,
                onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    var poll by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val snap = remember(tick, poll) { store.snapshot() }
    val perms = remember(tick, poll) { readPermissions(ctx) }
    val host = snap?.system?.host
    val task = snap?.tasks?.firstOrNull { it.status == "issued" || it.status == "in_progress" }
    val review = snap?.reviews?.lastOrNull()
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

        // 状态条：一行看完
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("终端状态", style = SystemTokens.Eyebrow)
                    Text("执行端权限 " + perms.grantedCount + "/4",
                        style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                }
                AssistChip(onClick = {}, enabled = false,
                    label = { Text(if (perms.grantedCount == 4) "已就绪" else "待配置") },
                    colors = AssistChipDefaults.assistChipColors(
                        disabledLabelColor = if (perms.grantedCount == 4) SystemTokens.Positive else SystemTokens.OnSurfaceVariant))
            }
        }

        if (task == null) {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("NO TASK", style = SystemTokens.Eyebrow)
                    Text("暂无进行中的任务", style = MaterialTheme.typography.titleMedium,
                        color = SystemTokens.OnSurface)
                    Text("系统发布后这里只显示当前一件事。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
        } else {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Column {
                    // 单一 primary 只在细条与主按钮，不铺满整张卡（M3 color roles）
                    Box(Modifier.fillMaxWidth().height(4.dp).background(SystemTokens.Primary))
                    Column(Modifier.padding(SystemTokens.Space4)) {
                    Text(SystemCopy.typeLabel(task.type) + "任务 · " + task.id,
                        style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                    Text(task.title, style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("交一份证据，系统审核。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        AssistChip(onClick = {}, enabled = false, label = { Text("截止 " + task.deadline.take(16)) },
                            colors = AssistChipDefaults.assistChipColors(disabledLabelColor = SystemTokens.OnSurface))
                        AssistChip(onClick = {}, enabled = false, label = { Text("+" + task.xp + " XP") },
                            colors = AssistChipDefaults.assistChipColors(disabledLabelColor = SystemTokens.OnSurface))
                    }
                    Button(onClick = onSubmit, shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                            contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                            .padding(top = SystemTokens.Space2)) { Text("提交验收材料") }
                    IconButton(onClick = { taskOpen = !taskOpen }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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

        // 次要信息默认折叠
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column(Modifier.padding(horizontal = SystemTokens.Space4)) {
                TextButton(onClick = { logOpen = !logOpen }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
                TextButton(onClick = onFeed) { Text("动态 →", color = SystemTokens.Primary) }
            }
        }
    }
}
