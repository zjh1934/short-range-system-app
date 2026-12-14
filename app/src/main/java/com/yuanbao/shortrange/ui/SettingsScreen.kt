package com.yuanbao.shortrange.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.BackendManager

/** 设置：M3 分组列表 + 可折叠诊断，工程细节不进一级信息层。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SyncStore, onBinding: () -> Unit, onLogBinding: () -> Unit,
                   onPermissions: () -> Unit, onSetup: () -> Unit, onUploadLogs: () -> Unit,
                   onSync: () -> Unit, onMessage: (String) -> Unit) {
    val refresh = rememberAppRefresh()
    val snap = remember(refresh) { store.snapshot() }
    var diag by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        Text("设置", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
        Text("界限 · 终端与内容", style = MaterialTheme.typography.bodySmall,
            color = SystemTokens.OnSurfaceVariant)
        Spacer(Modifier.height(SystemTokens.Space1))

        Text("终端", style = SystemTokens.Eyebrow)
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column {
                SettingsItem("只读令牌", store.tokenMasked(), onBinding)
                SettingsItem("日志令牌", store.logTokenMasked(), onLogBinding)
                SettingsItem("执行端权限", "权限与进阶能力", onPermissions)
                SettingsItem("上传日志", "把本机日志送到中转仓", onUploadLogs)
                SettingsItem("接收系统指令", "立刻拉一次权威快照", onSync)
                SettingsItem("重看引导", "三步说明，随时可以再看一次", onSetup)
            }
        }

        Text("内容", style = SystemTokens.Eyebrow)
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column(Modifier.padding(SystemTokens.Space4)) {
                Text("系统面板 v" + (snap?.panel?.version ?: 0),
                    style = MaterialTheme.typography.titleSmall, color = SystemTokens.OnSurface)
                Text("内容层由系统下发，改内容不发版。",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                Text("本应用不创建 VPN，不影响您常驻的网络工具；放行与到期回封走无障碍 + 高权限执行端。",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            }
        }

        Text("终端诊断", style = SystemTokens.Eyebrow)
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Column(Modifier.padding(horizontal = SystemTokens.Space4)) {
                TextButton(onClick = { diag = !diag }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (diag) "收起工程细节" else "点开看工程细节", color = SystemTokens.OnSurfaceVariant)
                }
                if (diag) {
                    Text("同步码 " + store.lastSyncCode() + " · " + store.lastSyncDetail(),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("快照 V" + (snap?.version ?: 0) + " · 面板 v" + (snap?.panel?.version ?: 0)
                        + " · 受管包 " + store.managedPackages().size + " 个",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("后端 " + BackendManager.label(currentBackend())
                        + " · ETag " + store.etag().take(12),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
    }
}

/** ADR-0027：诊断区读真实权限状态，不再用 select(false,false,true) 硬编码后端。 */
@Composable
private fun currentBackend(): com.yuanbao.shortrange.engine.Backend {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val p = readPermissions(ctx)
    return BackendManager.select(
        deviceOwner = com.yuanbao.shortrange.engine.DeviceOwnerBackend.state(ctx)
            == com.yuanbao.shortrange.engine.DeviceOwnerBackend.State.READY,
        shizuku = com.yuanbao.shortrange.engine.ShizukuBackend.state(ctx)
            == com.yuanbao.shortrange.engine.ShizukuBackend.State.READY,
        accessibility = p.accessibility)
}

@Composable
private fun SettingsItem(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, color = SystemTokens.OnSurface) },
        supportingContent = { Text(subtitle, color = SystemTokens.OnSurfaceVariant,
            style = MaterialTheme.typography.bodySmall, maxLines = 1) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            tint = SystemTokens.OnSurfaceVariant) },
        colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow),
        modifier = Modifier.clickable(onClick = onClick)
    )
}
