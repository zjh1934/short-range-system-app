package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.yuanbao.shortrange.util.PermissionChecker

/** 权限快照（普通数据类，可在 ON_RESUME 刷新时重新求值）。 */
data class PermissionSnapshot(
    val accessibility: Boolean, val overlay: Boolean, val usage: Boolean, val notifications: Boolean
) {
    val grantedCount: Int get() = listOf(accessibility, overlay, usage, notifications).count { it }
    val items: List<Pair<String, Boolean>>
        get() = listOf(
            "无障碍" to accessibility, "悬浮窗" to overlay,
            "用量" to usage, "通知" to notifications
        )
}

fun readPermissions(ctx: android.content.Context) = PermissionSnapshot(
    PermissionChecker.accessibilityEnabled(ctx),
    PermissionChecker.canDrawOverlays(ctx),
    PermissionChecker.usageAccess(ctx),
    PermissionChecker.notifications(ctx)
)

/** 官方 Compose 生命周期思路：ON_RESUME 时 tick++，让读取本返回值的组合重新计算权限状态。 */
@Composable
fun rememberResumeTick(): Int {
    var tick by remember { mutableStateOf(0) }
    val owner = LocalContext.current as? LifecycleOwner
    DisposableEffect(owner) {
        if (owner == null) {
            onDispose {}
        } else {
            val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
            owner.lifecycle.addObserver(obs)
            onDispose { owner.lifecycle.removeObserver(obs) }
        }
    }
    return tick
}

/**
 * 权限状态条：两列等权、短标签、单行不截断（ADR-0020 修复真机「无障碍服务 · 未获取」被裁成两行）。
 * 状态用文字而非仅靠颜色表达 [官方空状态/无障碍语义要求]。
 */
@Composable
fun PermissionStatusRow(perms: PermissionSnapshot) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("执行端权限 · 已获取 " + perms.grantedCount + "/4", style = SystemTokens.Eyebrow)
            Spacer(Modifier.height(SystemTokens.Space2))
            perms.items.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    row.forEach { (n, ok) -> PermissionTile(n, ok, Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(SystemTokens.Space2))
            }
        }
    }
}

@Composable
private fun RowScope.PermissionTile(name: String, ok: Boolean, modifier: Modifier = Modifier) {
    // ADR-0027：改中性色阶方块（ShapeMd），不再是「胶囊色底像按钮」的假 affordance；
    // 状态由色点 + 文字双重表达，不只靠颜色。
    Surface(shape = SystemTokens.ShapeMd,
        color = if (ok) SystemTokens.SurfaceHigh else SystemTokens.SurfaceLow,
        modifier = modifier.height(48.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = SystemTokens.Space3),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
            Surface(shape = SystemTokens.ShapeFull,
                color = if (ok) SystemTokens.Positive else SystemTokens.OnSurfaceVariant,
                modifier = Modifier.size(8.dp)) { }
            Text(name, style = MaterialTheme.typography.bodyMedium,
                color = SystemTokens.OnSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(if (ok) "已获取" else "未获取", style = MaterialTheme.typography.bodySmall,
                color = if (ok) SystemTokens.Positive else SystemTokens.OnSurfaceVariant,
                maxLines = 1)
        }
    }
}

/**
 * ADR-0027：全 App 统一刷新键 = ON_RESUME + RefreshBus 真实事件。
 * 替代每页 `LaunchedEffect{ while(true){ delay(1000); poll++ } }` 的伪实时轮询：
 * 那种写法让 6 个页面每秒重组并重复解析快照，却仍可能漏掉授权回调。
 */
@Composable
fun rememberAppRefresh(): Int {
    val resume = rememberResumeTick()
    val bus by com.yuanbao.shortrange.data.RefreshBus.tick.collectAsState()
    return resume + bus
}
