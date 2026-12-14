package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import kotlinx.coroutines.delay

/** 动态：系统发布的内容层。公告折叠，HTML 面板是内容不是本体。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(store: SyncStore, onOpenPanel: () -> Unit, onSync: () -> Unit,
               onMessage: (String) -> Unit) {
    var poll by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val snap = remember(poll) { store.snapshot() }
    val broadcasts = snap?.system?.broadcast.orEmpty()
    var openId by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
        verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        Text("动态", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
        Text("系统发布的任务公告与内容", style = MaterialTheme.typography.bodySmall,
            color = SystemTokens.OnSurfaceVariant)
        Spacer(Modifier.height(SystemTokens.Space1))

        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Column {
                Box(Modifier.fillMaxWidth().height(4.dp).background(SystemTokens.Primary))
                Column(Modifier.padding(SystemTokens.Space4)) {
                Text("系统面板 · 内容 v" + (snap?.panel?.version ?: 0),
                    style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                Text("系统面板", style = MaterialTheme.typography.titleMedium,
                    color = SystemTokens.OnSurface)
                Spacer(Modifier.height(SystemTokens.Space1))
                Text("系统下发的内容层 · 改内容不发版",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                Button(onClick = onOpenPanel, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                        .padding(top = SystemTokens.Space2)) { Text("打开系统面板") }
                }
            }
        }

        // 系统之手：什么时候什么软件可以用，下发后在这里能看见
        val rules = snap?.hand?.rules.orEmpty()
        val windows = store.unlockWindows()
        Card(shape = SystemTokens.ShapeLg,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
            Column(Modifier.padding(SystemTokens.Space4)) {
                Text("系统之手", style = SystemTokens.Eyebrow)
                Text("默认 " + (snap?.hand?.default ?: "allow") + " · 放行规则 " + rules.size
                    + " 条 · 生效窗口 " + windows.size + " 个",
                    style = MaterialTheme.typography.titleSmall, color = SystemTokens.OnSurface)
                if (rules.isEmpty() && windows.isEmpty()) {
                    Text("暂无放行规则。系统分析应用清单后下发，审核通过才签发限时窗口。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                } else {
                    rules.take(5).forEach { r ->
                        Text(r.packages.joinToString("、") + " · " + r.from + " ~ " + r.until,
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    }
                    windows.entries.take(5).forEach { (pkg, until) ->
                        Text(pkg + " · 放行至 " + java.text.SimpleDateFormat("MM-dd HH:mm",
                            java.util.Locale.getDefault()).format(java.util.Date(until)),
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.Positive)
                    }
                }
            }
        }

        if (broadcasts.isEmpty()) {
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("暂无公告", style = SystemTokens.Eyebrow)
                    Text("还没有系统公告", style = MaterialTheme.typography.bodyMedium,
                        color = SystemTokens.OnSurface)
                }
            }
        } else {
            broadcasts.asReversed().forEach { b ->
                Card(shape = SystemTokens.ShapeLg,
                    colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                    Column(Modifier.padding(SystemTokens.Space4)) {
                        Text(b.kind.uppercase() + " · " + b.id, style = SystemTokens.Eyebrow)
                        Text(b.text, style = MaterialTheme.typography.bodyMedium,
                            color = SystemTokens.OnSurface)
                        TextButton(onClick = { openId = if (openId == b.id) null else b.id }) {
                            Text(if (openId == b.id) "收起" else "详情", color = SystemTokens.Primary)
                        }
                        if (openId == b.id) {
                            Text("快照 V" + (snap?.version ?: 0) + " · 内容由系统侧签发，校验不过不渲染。",
                                style = MaterialTheme.typography.bodySmall,
                                color = SystemTokens.OnSurfaceVariant)
                        }
                    }
                }
            }
        }
        FilledTonalButton(onClick = onSync, shape = SystemTokens.ShapeFull,
            modifier = Modifier.fillMaxWidth().height(44.dp)) { Text("接收系统指令") }
    }
}
