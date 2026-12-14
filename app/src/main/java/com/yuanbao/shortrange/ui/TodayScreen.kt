package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/**
 * 今日（ADR-0032 重做）：**一屏只有一块内容 + 一个按钮**。
 *
 * 上一版被判定「首页一堆冗余垃圾」：标题+副标题+执行端卡+3 个 badge+放行卡+主按钮+
 * 公告折叠卡+日志折叠卡 = 7 个块。现在把公告、裁决、日志、动态全部移进二级页 `MoreScreen`，
 * 首页只回答一件事：现在哪些应用能用、还剩多久；以及一个动作：去藏宝箱用卡。
 * 执行端状态压成一行小字，不再单独占卡。
 */
@Composable
fun TodayScreen(store: SyncStore, onVault: () -> Unit, onMore: () -> Unit,
                onMessage: (String) -> Unit) {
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space6),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space4)) {

        // 唯一 hero（状态并进卡片 eyebrow，首页不再单独占一行文字块）
        Card(shape = SystemTokens.ShapeHero,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(SystemTokens.Space6),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("执行端 " + perms.grantedCount + "/4 · " + backend,
                    style = SystemTokens.Eyebrow, color = SystemTokens.OnSurfaceVariant)
                Spacer(Modifier.height(SystemTokens.Space2))
                if (top == null) {
                    Text("封禁中", style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("受管应用现在打不开", style = MaterialTheme.typography.bodyMedium,
                        color = SystemTokens.OnSurfaceVariant)
                } else {
                    Text(top.key.substringAfterLast('.').ifBlank { top.key },
                        style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurfaceVariant)
                    Text(leftMin.toString(), style = SystemTokens.HeroNumber,
                        color = SystemTokens.Primary)
                    Text("分钟后回封", style = MaterialTheme.typography.bodyMedium,
                        color = SystemTokens.OnSurfaceVariant)
                    if (windows.size > 1) {
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text("另有 " + (windows.size - 1) + " 个应用放行中",
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                }
            }
        }

        // 唯一主按钮
        Button(onClick = onVault, shape = SystemTokens.ShapeFull,
            colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                contentColor = SystemTokens.OnPrimary),
            modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("打开藏宝箱") }

        // 次级动作：轻量文本按钮，不占卡、不折叠
        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("更多 · 面板、公告与日志", color = SystemTokens.OnSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
