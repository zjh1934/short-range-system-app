package com.yuanbao.shortrange.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
 * 应用页（ADR-0027 再修）：
 * - 清单状态读 `SyncStore.markInventory` 的真实结果，不再硬编码「已回传」绿点；
 * - 「立即同步清单」有 loading 与结果反馈，Shizuku 五个操作共用一个真 busy 态防连点；
 * - 所有触控目标 ≥48dp、折叠符与兜底图标用真 Material 图标、中文短标签。
 * 名单由系统侧分析下发，宿主不勾选、不决定（ADR-0025 不变）。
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
    var syncing by remember { mutableStateOf(false) }
    val refresh = rememberAppRefresh()
    val usage = remember(refresh) { UsageEvidence.today(ctx) }
    val shizukuState = remember(refresh) { ShizukuBackend.state(ctx) }
    val managed = remember(refresh) { store.managedPackages() }
    val rules = remember(refresh) { store.snapshot()?.hand?.rules.orEmpty() }
    val inventoryCode = remember(refresh) { store.inventoryCode() }
    val inventoryCount = remember(refresh) { store.inventoryCount() }
    val inventoryAt = remember(refresh) { store.inventoryAt() }
    val inventoryOk = inventoryCode in 200..299

    // 事件驱动重取应用清单（含图标）：Worker 落库 / ON_RESUME 触发，不再每秒刷
    LaunchedEffect(refresh) {
        apps = withContext(Dispatchers.IO) { InstalledApps.launcherApps(ctx) }
    }
    // 清单结果一到就结束 loading（真实结果驱动，不是定时器假装卸完）
    LaunchedEffect(inventoryAt) { if (inventoryAt > 0L) syncing = false }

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

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    StatDot(inventoryLabel(inventoryCode, syncing),
                        if (inventoryOk) SystemTokens.Positive
                        else if (inventoryCode != 0 || syncing) SystemTokens.Error
                        else SystemTokens.OnSurfaceVariant)
                    StatDot("系统规则 " + rules.size,
                        if (rules.isEmpty()) SystemTokens.OnSurfaceVariant else SystemTokens.Primary)
                    StatDot("受管 " + managed.size,
                        if (managed.isEmpty()) SystemTokens.OnSurfaceVariant else SystemTokens.Primary)
                }
            }
            Spacer(Modifier.height(SystemTokens.Space2))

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
                            shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) {
                            Text(if (shizukuState == ShizukuBackend.State.READY) "管理端" else "连接", maxLines = 1)
                        }
                    }
                    TextButton(onClick = { shizukuOpen = !shizukuOpen },
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(if (shizukuOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            if (shizukuOpen) "收起" else "展开", tint = SystemTokens.Primary)
                        Spacer(Modifier.width(SystemTokens.Space1))
                        Text(if (shizukuOpen) "收起操作" else "高权限操作",
                            color = SystemTokens.Primary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (shizukuOpen) {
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
                                    FilledTonalButton(
                                        onClick = {
                                            if (!busy) {
                                                busy = true
                                                scope.launch {
                                                    val r = withContext(Dispatchers.IO) { block() }
                                                    busy = false; onMessage(r.message)
                                                }
                                            }
                                        },
                                        enabled = !busy, shape = SystemTokens.ShapeFull,
                                        contentPadding = PaddingValues(horizontal = SystemTokens.Space1),
                                        modifier = Modifier.weight(1f).height(48.dp)) {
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
                modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd)
            Spacer(Modifier.height(SystemTokens.Space2))

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (apps.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(SystemTokens.Space4),
                        contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Android, null, tint = SystemTokens.OnSurfaceVariant,
                                modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(SystemTokens.Space3))
                            Text("正在读取应用", style = MaterialTheme.typography.titleMedium,
                                color = SystemTokens.OnSurfaceVariant)
                        }
                    }
                } else if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(SystemTokens.Space4),
                        contentAlignment = Alignment.Center) {
                        Text("没有匹配的应用", style = MaterialTheme.typography.bodyMedium,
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
                                        modifier = Modifier.size(40.dp)) {
                                        if (a.icon != null) Image(bitmap = a.icon!!.asImageBitmap(),
                                            contentDescription = a.label, modifier = Modifier.fillMaxSize())
                                        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Android, a.label,
                                                tint = SystemTokens.OnSurfaceVariant)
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
                syncing = true
                InventoryWorker.enqueue(ctx)
                onMessage("叮——应用清单正在回传，系统会在沙盒里分析并下发规则")
            }, enabled = !syncing, shape = SystemTokens.ShapeFull,
                colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                    contentColor = SystemTokens.OnPrimary),
                modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(when {
                    syncing -> "回传中…"
                    inventoryOk -> "已回传 " + inventoryCount + " 个应用 · 重新回传"
                    inventoryCode != 0 -> "回传失败 · 重试"
                    else -> "立即同步清单"
                })
            }
        }
    }
}

private fun inventoryLabel(code: Int, syncing: Boolean): String = when {
    syncing -> "清单回传中"
    code in 200..299 -> "清单已回传"
    code != 0 -> "清单回传失败"
    else -> "清单未回传"
}

private fun shizukuLabel(s: ShizukuBackend.State) = when (s) {
    ShizukuBackend.State.NOT_INSTALLED -> "未安装"
    ShizukuBackend.State.NOT_RUNNING -> "服务未启动"
    ShizukuBackend.State.PERMISSION_REQUIRED -> "待授权"
    ShizukuBackend.State.READY -> "已连接"
}

@Composable private fun Dot(c: Color) = Surface(shape = SystemTokens.ShapeFull,
    color = c, modifier = Modifier.size(9.dp)) { }

@Composable private fun StatDot(label: String, c: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(c); Spacer(Modifier.width(SystemTokens.Space1))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
    }
}
