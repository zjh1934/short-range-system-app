package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.DeviceOwnerBackend
import com.yuanbao.shortrange.engine.ShizukuBackend
import kotlinx.coroutines.delay

/**
 * 全局状态条（ADR-0036 重写 TodayScreen；文件名保留以维持工程连续性）。
 *
 * 结构判断：**状态不是页面，是三个终端态目的地共享的一行**。原先「今日」是一整屏
 * hero + 主按钮，把诊断状态和动作面混进底栏平级目的地；M3 官方要求导航列承载
 * 3–5 个同一层级、同等重要的顶层目的地。现在 3 个目的地（面板/藏宝箱/设置）都挂
 * 同一条状态行，切到任何一屏都能看见「还剩几分钟」，且不占内容块、不放按钮。
 */
@Composable
fun SystemStatusBar(store: SyncStore) {
    val ctx = LocalContext.current
    val refresh = rememberAppRefresh()
    val perms = remember(refresh) { readPermissions(ctx) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }
    val windows = remember(refresh, nowMs) { store.unlockWindows().filterValues { it > nowMs } }
    val backend = when {
        DeviceOwnerBackend.state(ctx) == DeviceOwnerBackend.State.READY -> "设备所有者"
        ShizukuBackend.state(ctx) == ShizukuBackend.State.READY -> "Shizuku"
        perms.accessibility -> "无障碍"
        else -> "未接入"
    }
    val top = windows.maxByOrNull { it.value }
    val leftMin = top?.let { (it.value - nowMs) / 60_000 + 1 } ?: 0
    val status = if (top == null) "封禁中" else
        top.key.substringAfterLast('.').ifBlank { top.key } + " " + leftMin + " 分钟后回封"

    Row(Modifier.fillMaxWidth().height(36.dp)
            .padding(horizontal = SystemTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text("执行端 " + perms.grantedCount + "/4 · " + backend,
            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant,
            maxLines = 1, modifier = Modifier.weight(1f))
        Text(status, style = MaterialTheme.typography.bodySmall,
            color = if (top == null) SystemTokens.OnSurfaceVariant else SystemTokens.Primary,
            maxLines = 1)
    }
}
