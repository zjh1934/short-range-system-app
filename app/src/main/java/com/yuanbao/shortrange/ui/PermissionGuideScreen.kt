package com.yuanbao.shortrange.ui

import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.engine.Backend
import com.yuanbao.shortrange.engine.BackendManager
import com.yuanbao.shortrange.engine.DeviceOwnerBackend
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.util.PermissionChecker
import com.yuanbao.shortrange.util.RomCompat

/** M3E「Settings」模式：分组卡片 + 状态芯片，无分隔线、无彩色边条，token 化。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionGuideScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { tick = 1 }
    val acc = PermissionChecker.accessibilityEnabled(ctx)
    val overlay = PermissionChecker.canDrawOverlays(ctx)
    val usage = PermissionChecker.usageAccess(ctx)
    val notif = PermissionChecker.notifications(ctx)
    val shizuku = ShizukuBackend.state(ctx)
    val dhizuku = DeviceOwnerBackend.state(ctx)
    val backend = BackendManager.select(
        deviceOwner = dhizuku == DeviceOwnerBackend.State.READY,
        shizuku = shizuku == ShizukuBackend.State.READY,
        accessibility = acc
    )

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("权限引导", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3),
            contentPadding = PaddingValues(bottom = SystemTokens.Space12)) {
            item {
                Text("BACKEND · ${backend.name}", style = SystemTokens.Eyebrow)
                Spacer(Modifier.height(SystemTokens.Space1))
                Text(BackendManager.label(backend), style = MaterialTheme.typography.headlineSmall, color = SystemTokens.OnSurface)
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("当前机型：${RomCompat.detect()}。守护按 L2 → L1 → L0 自动降级，全部失效时只发提醒并保持锁定。",
                    style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurfaceVariant)
            }
            item { Text("L0 · 必给权限", style = SystemTokens.Eyebrow) }
            items(listOf(
                Triple("无障碍服务", acc, Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Triple("显示在其他应用上层", overlay, Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                Triple("使用情况访问", usage, Settings.ACTION_USAGE_ACCESS_SETTINGS),
                Triple("通知权限", notif, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            )) { (name, ok, action) ->
                PermissionRow(name = name, state = if (ok) "已开启" else "未开启", ok = ok) {
                    runCatching {
                        ctx.startActivity(android.content.Intent(action).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            item { Text("L1 / L2 · 进阶高权限", style = SystemTokens.Eyebrow) }
            item {
                AdvancedCard("Shizuku", "ADB/shell 级精确探测，重启后可能需要重新激活", shizuku.name,
                    onAction = { ShizukuBackend.requestPermission() })
            }
            item {
                AdvancedCard("Dhizuku / 设备所有者", DeviceOwnerBackend.activationHint(), dhizuku.name,
                    onAction = null)
            }
            item { Text("本机型白名单入口", style = SystemTokens.Eyebrow) }
            items(RomCompat.jumps()) { link ->
                Card(shape = SystemTokens.ShapeXl,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text(link.title, style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                        Spacer(Modifier.height(SystemTokens.Space1))
                        Text(link.desc, style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        FilledTonalButton(onClick = { RomCompat.open(ctx, link) }, shape = SystemTokens.ShapeFull,
                            modifier = Modifier.height(48.dp)) { Text("去开启") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(name: String, state: String, ok: Boolean, onOpen: () -> Unit) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(SystemTokens.Space4).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)
                Text(state, style = MaterialTheme.typography.bodySmall,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant)
            }
            FilledTonalButton(onClick = onOpen, shape = SystemTokens.ShapeFull,
                modifier = Modifier.height(48.dp)) { Text(if (ok) "查看" else "去开启") }
        }
    }
}

@Composable
private fun AdvancedCard(name: String, desc: String, state: String, onAction: (() -> Unit)?) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
            Spacer(Modifier.height(SystemTokens.Space1))
            Text("状态：$state", style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(desc, style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            if (onAction != null) {
                Spacer(Modifier.height(SystemTokens.Space2))
                FilledTonalButton(onClick = onAction, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.height(48.dp)) { Text("请求授权") }
            }
        }
    }
}
