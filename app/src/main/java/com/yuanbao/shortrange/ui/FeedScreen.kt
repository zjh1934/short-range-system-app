package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore

/**
 * 面板（ADR-0033 重做）：底栏第 4 项直接叫「面板」，第一屏唯一主按钮就是「打开系统面板」，
 * 不再让用户穿过动态、公告、系统之手好几层才找到内容层。
 * 公告从「每条一张大卡」压成一行文字；系统之手状态收成一行小字。
 */
@Composable
fun FeedScreen(store: SyncStore, onOpenPanel: () -> Unit, onSync: () -> Unit,
               onMessage: (String) -> Unit) {
    val refresh = rememberAppRefresh()
    val snap = remember(refresh) { store.snapshot() }
    val broadcasts = snap?.system?.broadcast.orEmpty()
    val rules = snap?.hand?.rules.orEmpty()
    val windows = store.unlockWindows()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {
        Text("面板", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
        Text("系统下发的内容层 · 内容 v" + (snap?.panel?.version ?: 0),
            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

        // 唯一 hero：系统面板直达，改内容不发版
        Card(shape = SystemTokens.ShapeHero,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(SystemTokens.Space6),
                horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Text("系统面板", style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                Text("系统发下来的内容都在这里", style = MaterialTheme.typography.titleMedium,
                    color = SystemTokens.OnSurface)
                Button(onClick = onOpenPanel, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("打开系统面板") }
            }
        }

        Text("系统之手", style = SystemTokens.Eyebrow)
        Text("默认 " + (snap?.hand?.default ?: "allow") + " · 放行规则 " + rules.size
            + " 条 · 生效窗口 " + windows.size + " 个",
            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        rules.take(5).forEach { r ->
            Text(r.packages.joinToString("、") + " · " + r.from + " ~ " + r.until,
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }

        Text("系统公告", style = SystemTokens.Eyebrow)
        if (broadcasts.isEmpty()) {
            Text("还没有系统公告", style = MaterialTheme.typography.bodySmall,
                color = SystemTokens.OnSurfaceVariant)
        } else {
            broadcasts.asReversed().take(8).forEach { b ->
                Text("· " + b.text, style = MaterialTheme.typography.bodySmall,
                    color = SystemTokens.OnSurface)
            }
        }
        TextButton(onClick = { onSync(); onMessage(SystemCopy.syncRequested()) },
            modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("接收系统指令", color = SystemTokens.OnSurfaceVariant)
        }
    }
}
