package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.BackendManager

/**
 * 「更多」二级页（ADR-0032）：把首页原来堆着的任务公告、裁决、日志、工程诊断收进来。
 * 首页只留一块 hero；这些信息想看时进这一页，不在主界面抢视觉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(store: SyncStore, onBack: () -> Unit, onFeed: () -> Unit,
               onOpenPanel: () -> Unit, onSync: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val refresh = rememberAppRefresh()
    val snap = remember(refresh) { store.snapshot() }
    val task = snap?.tasks?.firstOrNull { it.status == "issued" || it.status == "in_progress" }
    val review = snap?.reviews?.lastOrNull()

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(
                title = { Text("更多", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回",
                            tint = SystemTokens.OnSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {

            if (task != null) {
                Card(shape = SystemTokens.ShapeLg,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                    Column(Modifier.padding(SystemTokens.Space4),
                        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
                        Text(SystemCopy.typeLabel(task.type) + "任务 · " + task.id,
                            style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                        Text(task.title, style = MaterialTheme.typography.titleMedium,
                            color = SystemTokens.OnSurface)
                        Text("证据：" + task.evidence.joinToString("、"),
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        task.narrative.takeIf { it.isNotBlank() }?.let { Text(it,
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                        task.reward?.text?.let { Text("奖励：" + it,
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                    }
                }
            }

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4),
                    verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
                    Text("系统日志", style = SystemTokens.Eyebrow)
                    Text(review?.let { it.taskId + "：" + it.reason } ?: "暂无裁决",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    snap?.system?.broadcast?.lastOrNull()?.let { Text(it.text,
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) }
                }
            }

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4),
                    verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
                    Text("终端诊断", style = SystemTokens.Eyebrow)
                    Text("同步码 " + store.lastSyncCode() + " · " + store.lastSyncDetail(),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("快照 V" + (snap?.version ?: 0) + " · 受管包 " +
                        store.managedPackages().size + " 个 · ETag " + store.etag().take(12),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    val perms = readPermissions(ctx)
                    Text("后端 " + BackendManager.label(BackendManager.select(
                        deviceOwner = com.yuanbao.shortrange.engine.DeviceOwnerBackend.state(ctx)
                            == com.yuanbao.shortrange.engine.DeviceOwnerBackend.State.READY,
                        shizuku = com.yuanbao.shortrange.engine.ShizukuBackend.state(ctx)
                            == com.yuanbao.shortrange.engine.ShizukuBackend.State.READY,
                        accessibility = perms.accessibility)),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }

            Button(onClick = onOpenPanel, shape = SystemTokens.ShapeFull,
                modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("打开系统面板") }
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                FilledTonalButton(onClick = onFeed, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.weight(1f).height(48.dp)) { Text("公告") }
                FilledTonalButton(onClick = { onSync(); onMessage(SystemCopy.syncRequested()) },
                    shape = SystemTokens.ShapeFull,
                    modifier = Modifier.weight(1f).height(48.dp)) { Text("接收指令") }
            }
        }
    }
}
