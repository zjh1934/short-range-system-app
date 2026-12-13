package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
            "无障碍服务" to accessibility, "悬浮窗" to overlay,
            "使用情况访问" to usage, "通知" to notifications
        )
}

fun readPermissions(ctx: android.content.Context) = PermissionSnapshot(
    PermissionChecker.accessibilityEnabled(ctx),
    PermissionChecker.canDrawOverlays(ctx),
    PermissionChecker.usageAccess(ctx),
    PermissionChecker.notifications(ctx)
)

/**
 * 官方 Compose 生命周期思路：ON_RESUME 时 tick++，让读取本返回值的组合重新计算权限状态。
 * 侧载 APP 从系统设置返回时，这是「开关已开但界面还是灰的」的标准解法。
 */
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

/** 宿主可见的权限状态条：四项「已获取 / 未获取」即时显示，不靠颜色单通道。 */
@Composable
fun PermissionStatusRow(perms: PermissionSnapshot) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("TERMINAL PERMISSIONS · 已获取 ${perms.grantedCount}/4", style = SystemTokens.Eyebrow)
            Spacer(Modifier.height(SystemTokens.Space2))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                // 不用 wrapContent 的 FlowRow（依赖版本差异），用等权列保证稳定编译
                perms.items.take(2).forEach { (n, ok) -> PermissionChip(n, ok, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                perms.items.drop(2).forEach { (n, ok) -> PermissionChip(n, ok, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RowScope.PermissionChip(name: String, ok: Boolean, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = {},
        label = { Text(if (ok) "$name · 已获取" else "$name · 未获取") },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceLow,
            labelColor = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant
        ),
        shape = SystemTokens.ShapeFull,
        modifier = modifier.height(36.dp)
    )
}
