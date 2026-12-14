package com.yuanbao.shortrange.ui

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
import com.yuanbao.shortrange.engine.DeviceOwnerBackend
import com.yuanbao.shortrange.engine.ShizukuBackend
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 今日（ADR-0031 重做）：自用仪表盘，不再一屏翻到底。
 *
 * 宿主自己用、权限全给、不会卸载，所以首页只回答三件事：
 * ① 执行端现在硬不硬（权限 + 后端档位）② 哪些应用现在能开、还剩多久 ③ 去藏宝箱用卡。
 * 任务公告、裁决日志、工程细节一律收进折叠区；唯一主按钮是「打开藏宝箱」。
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
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }
    val windows = remember(refresh, nowMs) { store.unlockWindows().filterValues { it > nowMs } }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var taskOpen by remember { mutableStateOf(false) }
    var logOpen by remember { mutableStateOf(false) }
    val backend = when {
        DeviceOwnerBackend.state(ctx) == DeviceOwnerBackend.State.READY -> "设备所有者"
        ShizukuBackend.state(ctx) == ShizukuBackend.State.READY -> "Shizuku"
        perms.accessibility -> "无障碍"
        else -> "未接入"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        Text("今日", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = SystemTokens.OnSurface)
        Text("界限 · 宿主 Lv." + (host?.level ?: 1) + " " + (host?.title ?: "未激活"),
            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

        // ① 执行端状态：权限、后端档位、放行数量，一屏看完
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Column(Modifier.padding(SystemTokens.Space4),
                verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("执行端", style = SystemTokens.Eyebrow)
                    InfoBadge(if (perms.grantedCount == 4) "已就绪" else "待配置",
                        if (perms.grantedCount == 4) SystemTokens.Positive else SystemTokens.OnSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    InfoBadge("权限 " + perms.grantedCount + "/4")
                    InfoBadge(backend)
                    InfoBadge("放行 " + windows.size)
                }
            }
        }

        // ② 软件真正管住的东西：哪些应用现在能开、还剩几分钟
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
                        Text("受管应用保持封禁", style = MaterialTheme.typography.bodyMedium,
                            color = SystemTokens.OnSurface)
                    }
                    Text("用一张藏宝箱里的卡券换一段时间。",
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
                            InfoBadge("剩 " + ((until - nowMs) / 60_000 + 1) + " 分钟", SystemTokens.Positive)
                        }
                    }
                }
            }
        }

        // ③ 一屏唯一主按钮
        Button(onClick = onRedeem, shape = SystemTokens.ShapeFull,
            colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                contentColor = SystemTokens.OnPrimary),
            modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("打开藏宝箱") }

        // 公告折叠：任务发布与验收都在对话窗口，这里只显示公告
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column {
                TextButton(onClick = { taskOpen = !taskOpen }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (taskOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            null, tint = SystemTokens.OnSurfaceVariant)
                        Text("系统公告" + (task?.let { " · " + it.title } ?: ""),
                            color = SystemTokens.OnSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
                if (taskOpen) {
                    Column(Modifier.padding(horizontal = SystemTokens.Space4,
                        vertical = SystemTokens.Space2),
                        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
                        if (task == null) Text("暂无进行中的任务。任务在对话窗口发布。",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        else {
                            Text(SystemCopy.typeLabel(task.type) + "任务 · " + task.id,
                                style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                            Text(task.title, style = MaterialTheme.typography.titleMedium,
                                color = SystemTokens.OnSurface)
                            Text("证据：" + task.evidence.joinToString("、"),
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                            Text(task.narrative, style = MaterialTheme.typography.bodySmall,
                                color = SystemTokens.OnSurfaceVariant)
                            task.reward?.text?.let { Text("奖励：" + it,
                                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                        }
                        TextButton(onClick = onFeed) { Text("看动态", color = SystemTokens.Primary) }
                    }
                }
            }
        }

        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column {
                TextButton(onClick = { logOpen = !logOpen }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (logOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            null, tint = SystemTokens.OnSurfaceVariant)
                        Text("最近裁决与系统日志", color = SystemTokens.OnSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (logOpen) {
                    Column(Modifier.padding(horizontal = SystemTokens.Space4,
                        vertical = SystemTokens.Space2)) {
                        Text(review?.let { it.taskId + "：" + it.reason } ?: "暂无裁决",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        snap?.system?.broadcast?.lastOrNull()?.let { Text(it.text,
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                    }
                }
            }
        }
    }
}
