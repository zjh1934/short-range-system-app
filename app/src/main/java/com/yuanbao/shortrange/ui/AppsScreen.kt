package com.yuanbao.shortrange.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.apps.InstalledApp
import com.yuanbao.shortrange.apps.InstalledApps
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UsageEvidence
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.engine.ShizukuExecutor
import com.yuanbao.shortrange.sync.InventoryWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用页（ADR-0025 重做）：图形界面为主 —— 真实应用图标、名称、今日时长、状态点。
 * 宿主不勾选、不决定：清单自动回传中转仓，系统侧在沙盒分析后下发 hand.rules / lock_policy。
 * Shizuku 授权入口按「未装 / 服务未起 / 待授权 / 已连接」给不同动作，不再只反射一个按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(store: SyncStore, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var query by remember { mutableStateOf("") }
    var shizukuOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val tick = rememberResumeTick()
    val usage = remember(tick) { UsageEvidence.today(ctx) }
    val shizukuState = remember(tick) { ShizukuBackend.state(ctx) }
    val managed = remember(tick) { store.managedPackages() }
    val rules = remember(tick) { store.snapshot()?.hand?.rules.orEmpty() }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { InstalledApps.launcherApps(ctx) } }
    val shown = apps.filter { query.isBlank() || it.label.contains(query, true)
        || it.packageName.contains(query, true) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).padding(horizontal = SystemTokens.Space4)
            .padding(top = SystemTokens.Space3)) {
            Text("应用", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Text(apps.size.toString() + " 个已装 · " + rules.size + " 条系统规则",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            Spacer(Modifier.height(SystemTokens.Space2))

            // 图形化状态条：三个状态点 + 短标签，零长句
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    StatDot("清单已回传", SystemTokens.Positive)
                    StatDot("系统规则 " + rules.size, if (rules.isEmpty()) SystemTokens.OnSurfaceVariant else SystemTokens.Primary)
                    StatDot("受管 " + managed.size, if (managed.isEmpty()) SystemTokens.OnSurfaceVariant else SystemTokens.Primary)
                }
            }
            Spacer(Modifier.height(SystemTokens.Space2))

            // Shizuku 授权入口：一个动作按钮，状态用色点
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space3)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(if (shizukuState == ShizukuBackend.State.READY) SystemTokens.Positive
                                else SystemTokens.OnSurfaceVariant)
                            Spacer(Modifier.width(SystemTokens.Space2))
                            Text("Shizuku · " + shizukuLabel(shizukuState),
                                style = MaterialTheme.typography.titleSmall, color = SystemTokens.OnSurface)
                        }
                        FilledTonalButton(onClick = { ShizukuBackend.requestPermission(ctx) },
                            shape = SystemTokens.ShapeFull, modifier = Modifier.height(36.dp)) {
                            Text(if (shizukuState == ShizukuBackend.State.READY) "管理端" else "连接", maxLines = 1)
                        }
                    }
                    TextButton(onClick = { shizukuOpen = !shizukuOpen }) {
                        Text(if (shizukuOpen) "收起操作 ▴" else "高权限操作 ▾", color = SystemTokens.Primary)
                    }
                    if (shizukuOpen) {
                        // 两行等权网格，每行最多 3 个，触控目标 ≥44dp（逐屏审查 2-apps.png）
                        val ops = listOf<Pair<String, () -> ShizukuExecutor.Op>>(
                            "隐藏" to { ShizukuExecutor.applyHidden(ctx, managed, true) },
                            "恢复" to { ShizukuExecutor.applyHidden(ctx, managed, false) },
                            "冻结" to { ShizukuExecutor.applySuspended(ctx, managed, true) },
                            "解冻" to { ShizukuExecutor.applySuspended(ctx, managed, false) },
                            "强停" to { ShizukuExecutor.forceStop(ctx, managed) }
                        )
                        ops.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                                row.forEach { (name, block) ->
                                    FilledTonalButton(onClick = { op(busy, scope, onMessage, block) },
                                        shape = SystemTokens.ShapeFull,
                                        contentPadding = PaddingValues(horizontal = SystemTokens.Space1),
                                        modifier = Modifier.weight(1f).height(44.dp)) {
                                        Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(SystemTokens.Space2))
                        }
                    }
                }
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            OutlinedTextField(value = query, onValueChange = { query = it },
                placeholder = { Text("搜索应用") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeFull)
            Spacer(Modifier.height(SystemTokens.Space2))

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (apps.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(SystemTokens.Space4)) {
                        Text("读取中…", style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = SystemTokens.Space3)) {
                        items(shown, key = { it.packageName }) { a ->
                            val fg = usage.of(a.packageName)
                            val under = a.packageName in managed
                            ListItem(
                                headlineContent = { Text(a.label, maxLines = 1,
                                    color = SystemTokens.OnSurface) },
                                supportingContent = { Text(
                                    a.packageName + if (fg > 0L) " · " + UsageEvidence.human(fg) else "",
                                    maxLines = 1, style = MaterialTheme.typography.bodySmall,
                                    color = SystemTokens.OnSurfaceVariant) },
                                leadingContent = {
                                    Surface(shape = SystemTokens.ShapeMd,
                                        color = SystemTokens.SurfaceContainer,
                                        modifier = Modifier.size(38.dp)) {
                                        if (a.icon != null) Image(bitmap = a.icon!!.asImageBitmap(),
                                            contentDescription = a.label, modifier = Modifier.fillMaxSize())
                                        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("▦", color = SystemTokens.Primary)
                                        }
                                    }
                                },
                                trailingContent = { Dot(when {
                                    under -> SystemTokens.Primary
                                    a.system -> SystemTokens.OnSurfaceVariant
                                    else -> SystemTokens.Positive
                                }) },
                                colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow))
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = SystemTokens.Space4,
            vertical = SystemTokens.Space2)) {
            Button(onClick = {
                InventoryWorker.enqueue(ctx)
                onMessage("叮——应用清单正在回传，系统会在沙盒里分析并下发规则")
            }, shape = SystemTokens.ShapeFull,
                colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                    contentColor = SystemTokens.OnPrimary),
                modifier = Modifier.fillMaxWidth().height(44.dp)) { Text("立即同步清单") }
        }
    }
}

private fun shizukuLabel(s: ShizukuBackend.State) = when (s) {
    ShizukuBackend.State.NOT_INSTALLED -> "未安装"
    ShizukuBackend.State.NOT_RUNNING -> "服务未启动"
    ShizukuBackend.State.PERMISSION_REQUIRED -> "待授权"
    ShizukuBackend.State.READY -> "已连接"
}

private fun op(busy: Boolean,
               scope: kotlinx.coroutines.CoroutineScope, onMessage: (String) -> Unit,
               block: () -> ShizukuExecutor.Op) {
    if (busy) return
    scope.launch { onMessage(withContext(Dispatchers.IO) { block() }.message) }
}

@Composable private fun Dot(c: Color) = Surface(shape = SystemTokens.ShapeFull,
    color = c, modifier = Modifier.size(9.dp)) { }

@Composable private fun StatDot(label: String, c: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(c); Spacer(Modifier.width(SystemTokens.Space1))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
    }
}

