package com.yuanbao.shortrange.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.engine.BackendManager
import com.yuanbao.shortrange.engine.DeviceOwnerBackend
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.util.RomCompat

/**
 * 权限引导（ADR-0033 重做）：4 项 L0 权限收进**一张卡里的 4 行紧凑 ListItem**，
 * 不再每项一张大卡 + 48dp 按钮铺一屏（用户实测「权限页做得那么大，一排一个一个」）。
 *
 * intent 接口也修对：悬浮窗必须带 `package:` URI 才直达本应用；通知设置必须带
 * `EXTRA_APP_PACKAGE`（+ uid 作 EXTRA_CHANNEL_ID 兜底），否则跳到系统总列表找不到自己。
 * L0 行高统一、状态用色点和对勾，不重复写「已开启 / 未开启」两行字。
 * ADR-0036 / B25：4/4 拿全后整块收成一行「执行端已就绪」，引导态自动退场。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionGuideScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val refresh = rememberAppRefresh()
    val perms = remember(refresh) { readPermissions(ctx) }
    val shizuku = remember(refresh) { ShizukuBackend.state(ctx) }
    val dhizuku = remember(refresh) { DeviceOwnerBackend.state(ctx) }
    val backend = BackendManager.select(
        deviceOwner = dhizuku == DeviceOwnerBackend.State.READY,
        shizuku = shizuku == ShizukuBackend.State.READY,
        accessibility = perms.accessibility
    )

    fun open(action: String) {
        val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        when (action) {
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION ->
                i.data = Uri.parse("package:" + ctx.packageName)
            Settings.ACTION_APP_NOTIFICATION_SETTINGS -> {
                i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                i.putExtra(Settings.EXTRA_CHANNEL_ID, ctx.applicationInfo.uid)
            }
        }
        runCatching { ctx.startActivity(i) }
    }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("执行端权限", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {

            Text("当前执行端", style = SystemTokens.Eyebrow)
            Text(BackendManager.label(backend), style = MaterialTheme.typography.titleLarge,
                color = SystemTokens.OnSurface)
            Text(RomCompat.detect() + " · L2 → L1 → L0 自动降级",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            Text("L0 · 必给权限", style = SystemTokens.Eyebrow)
            // ADR-0036 / B25：拿全 4/4 后收成一行「执行端已就绪」，引导态不再常驻 4 行。
            if (perms.grantedCount == 4) {
                Card(shape = SystemTokens.ShapeLg,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                    ListItem(
                        headlineContent = { Text("执行端已就绪 · 4/4 已获取",
                            color = SystemTokens.OnSurface, maxLines = 1) },
                        supportingContent = { Text("四项必给权限都已拿到",
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant) },
                        leadingContent = {
                            Surface(shape = SystemTokens.ShapeFull, color = SystemTokens.Positive,
                                modifier = Modifier.size(8.dp)) { }
                        },
                        trailingContent = { Icon(Icons.Filled.Check, null, tint = SystemTokens.Positive) },
                        colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                }
            } else {
                Card(shape = SystemTokens.ShapeLg,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                    Column {
                        PermRow("无障碍服务", perms.accessibility) { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
                        PermRow("显示在其他应用上层", perms.overlay) { open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                        PermRow("使用情况访问", perms.usage) { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
                        PermRow("通知权限", perms.notifications) { open(Settings.ACTION_APP_NOTIFICATION_SETTINGS) }
                    }
                }
            }

            Text("进阶高权限", style = SystemTokens.Eyebrow)
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column {
                    ListItem(
                        headlineContent = { Text("Shizuku", color = SystemTokens.OnSurface) },
                        supportingContent = { Text(shizuku.name + " · shell 级隐藏/冻结/强停",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) },
                        trailingContent = {
                            TextButton(onClick = { ShizukuBackend.requestPermission(ctx) },
                                modifier = Modifier.height(48.dp)) { Text("请求授权") }
                        },
                        colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                    ListItem(
                        headlineContent = { Text("Dhizuku / 设备所有者", color = SystemTokens.OnSurface) },
                        supportingContent = { Text(dhizuku.name + " · 设备所有者级策略",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant) },
                        colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                }
            }

            Text("本机型白名单入口", style = SystemTokens.Eyebrow)
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column {
                    RomCompat.jumps().forEach { link ->
                        ListItem(
                            headlineContent = { Text(link.title, color = SystemTokens.OnSurface) },
                            supportingContent = { Text(link.desc, style = MaterialTheme.typography.bodySmall,
                                color = SystemTokens.OnSurfaceVariant, maxLines = 1) },
                            trailingContent = {
                                TextButton(onClick = { RomCompat.open(ctx, link) },
                                    modifier = Modifier.height(48.dp)) { Text("去开启") }
                            },
                            colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                    }
                }
            }
        }
    }
}

/** 单行紧凑权限项：色点 + 名称 + 状态字 + 一个 48dp 文字按钮，不铺满屏。 */
@Composable
private fun PermRow(name: String, ok: Boolean, onOpen: () -> Unit) {
    ListItem(
        headlineContent = { Text(name, color = SystemTokens.OnSurface, maxLines = 1) },
        supportingContent = { Text(if (ok) "已获取" else "未获取",
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) SystemTokens.Positive else SystemTokens.OnSurfaceVariant) },
        leadingContent = {
            Surface(shape = SystemTokens.ShapeFull,
                color = if (ok) SystemTokens.Positive else SystemTokens.OnSurfaceVariant,
                modifier = Modifier.size(8.dp)) { }
        },
        trailingContent = {
            TextButton(onClick = onOpen, modifier = Modifier.height(48.dp)) {
                if (ok) Icon(Icons.Filled.Check, null, tint = SystemTokens.Positive)
                else Icon(Icons.Filled.ChevronRight, null, tint = SystemTokens.OnSurfaceVariant)
                Spacer(Modifier.width(2.dp))
                Text(if (ok) "查看" else "去开启", color = SystemTokens.OnSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
}
