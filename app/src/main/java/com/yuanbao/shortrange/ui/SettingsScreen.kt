package com.yuanbao.shortrange.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.BackendManager
import com.yuanbao.shortrange.sync.LogUploadWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 设置（ADR-0033 重做）：把「详细日志」收成一个完整分组——自动定时上传开关、
 * 立即上传、上次成功时间、日志令牌，不再只有一个干巴巴的「上传日志」行。
 * 「内容」分组里的系统面板改成可点击直达（之前只有文字，面板藏得深）。
 * 工程解释性长句全部下沉到折叠的诊断区。
 * ADR-0036：应用清单与公告日志降为设置里的二级页，底栏只留 3 个同层级目的地。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: SyncStore, onBinding: () -> Unit, onLogBinding: () -> Unit,
                   onPermissions: () -> Unit, onSetup: () -> Unit, onUploadLogs: () -> Unit,
                   onOpenPanel: () -> Unit, onApps: () -> Unit, onMore: () -> Unit,
                   onSync: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val refresh = rememberAppRefresh()
    val snap = remember(refresh) { store.snapshot() }
    var diag by remember { mutableStateOf(false) }
    var autoLog by remember(refresh) { mutableStateOf(store.autoLogUpload()) }
    val lastAt = remember(refresh) { store.logUploadAt() }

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
                SettingsItem("执行端权限", "权限与进阶能力", onPermissions)
                SettingsItem("接收系统指令", "立刻拉一次权威快照", onSync)
                SettingsItem("重看引导", "三步说明，随时可以再看一次", onSetup)
                SettingsItem("受管应用", "本机清单与系统规则", onApps)
                SettingsItem("公告与日志", "系统裁决与终端诊断", onMore)
            }
        }

        Text("详细日志", style = SystemTokens.Eyebrow)
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column {
                ListItem(
                    headlineContent = { Text("定时自动上传", color = SystemTokens.OnSurface) },
                    supportingContent = {
                        Text("每 30 分钟一次 · 联网才发",
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    },
                    trailingContent = {
                        Switch(checked = autoLog, onCheckedChange = { on ->
                            autoLog = on
                            store.setAutoLogUpload(on)
                            if (on) LogUploadWorker.schedule(ctx) else LogUploadWorker.cancelPeriodic(ctx)
                            onMessage(if (on) "叮——详细日志已开启定时上传" else "叮——已关闭定时上传，仍可手动上传")
                        })
                    },
                    colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                SettingsItem("立即上传日志", "把本机日志送到中转仓", {
                    LogUploadWorker.enqueue(ctx, manual = true)
                    onUploadLogs()
                })
                SettingsItem("日志令牌", store.logTokenMasked(), onLogBinding)
                ListItem(
                    headlineContent = { Text("上次上传", color = SystemTokens.OnSurface) },
                    supportingContent = {
                        Text(if (lastAt == 0L) "还没有成功上传过"
                             else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(lastAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    },
                    colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
            }
        }

        Text("内容", style = SystemTokens.Eyebrow)
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
            Column {
                SettingsItem("系统面板 v" + (snap?.panel?.version ?: 0),
                    "打开系统下发的内容层", onOpenPanel)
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
                    Text("后端 " + BackendManager.label(currentBackend()),
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Text("内容层由系统下发，改内容不发版。本应用不创建 VPN，不影响常驻网络工具；放行与到期回封走无障碍 + 高权限执行端。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
    }
}

/** ADR-0027：诊断区读真实权限状态，不再用 select(false,false,true) 硬编码后端。 */
@Composable
private fun currentBackend(): com.yuanbao.shortrange.engine.Backend {
    val ctx = LocalContext.current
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
