package com.yuanbao.shortrange.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.apps.InstalledApp
import com.yuanbao.shortrange.apps.InstalledApps
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.UsageEvidence
import com.yuanbao.shortrange.engine.ShizukuBackend
import com.yuanbao.shortrange.engine.ShizukuExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用页（ADR-0023）：「获取应用列表」的真正用途 —— 让宿主亲手勾选要锁哪些应用。
 * 名单存本机并直接进 Enforcer 判断；Shizuku 就绪时还能一键隐藏/恢复（不再只探活）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(store: SyncStore, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var selected by remember { mutableStateOf(store.managedPackages()) }
    var query by remember { mutableStateOf("") }
    var shizukuOpen by remember { mutableStateOf(false) }
    var shizukuState by remember { mutableStateOf(ShizukuBackend.State.NOT_INSTALLED) }
    var busy by remember { mutableStateOf(false) }
    val usage = remember(tick) { UsageEvidence.today(ctx) }
    val tick = rememberResumeTick()
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { InstalledApps.launcherApps(ctx) }
        shizukuState = ShizukuBackend.state(ctx)
    }
    LaunchedEffect(tick) { shizukuState = ShizukuBackend.state(ctx) }
    val shown = apps.filter { query.isBlank() || it.label.contains(query, true)
        || it.packageName.contains(query, true) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).padding(horizontal = SystemTokens.Space4)
            .padding(top = SystemTokens.Space3)) {
            Text("应用", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Text("勾选要管住的应用 · 已选 " + selected.size + " 个",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            Spacer(Modifier.height(SystemTokens.Space2))

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("为什么列应用给你", style = MaterialTheme.typography.titleMedium,
                            color = SystemTokens.OnSurface)
                        AssistChip(onClick = {}, enabled = false,
                            label = { Text(selected.size.toString() + " / " + apps.size) },
                            colors = AssistChipDefaults.assistChipColors(disabledLabelColor = SystemTokens.Primary))
                    }
                    Spacer(Modifier.height(SystemTokens.Space1))
                    Text("拿到应用列表，就是为了让你亲手指定要锁哪些。清单存在本机，保存后才会进入封禁判断；不勾任何应用，一个都不会拦。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    TextButton(onClick = { shizukuOpen = !shizukuOpen }) {
                        Text(if (shizukuOpen) "Shizuku 能做什么 ▴" else "Shizuku 能做什么 ▾",
                            color = SystemTokens.Primary)
                    }
                    if (shizukuOpen) {
                        Text("状态：" + shizukuState.name + "。授权后借 shell 身份隐藏 / 冻结 / 强停已勾选应用，不只是无障碍踢回桌面。",
                            style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2),
                            modifier = Modifier.padding(top = SystemTokens.Space2)) {
                            FilledTonalButton(onClick = { ShizukuBackend.requestPermission() },
                                shape = SystemTokens.ShapeFull) { Text("请求授权") }
                            FilledTonalButton(onClick = {
                                busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        ShizukuExecutor.applyHidden(ctx, selected, true)
                                    }
                                    busy = false; onMessage(r.message)
                                }
                            }, enabled = !busy, shape = SystemTokens.ShapeFull) { Text("隐藏已选") }
                            OutlinedButton(onClick = {
                                busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        ShizukuExecutor.applyHidden(ctx, selected, false)
                                    }
                                    busy = false; onMessage(r.message)
                                }
                            }, enabled = !busy, shape = SystemTokens.ShapeFull) { Text("恢复") }
                            FilledTonalButton(onClick = {
                                busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        ShizukuExecutor.applySuspended(ctx, selected, true)
                                    }
                                    busy = false; onMessage(r.message)
                                }
                            }, enabled = !busy, shape = SystemTokens.ShapeFull) { Text("冻结已选") }
                            OutlinedButton(onClick = {
                                busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) {
                                        ShizukuExecutor.applySuspended(ctx, selected, false)
                                    }
                                    busy = false; onMessage(r.message)
                                }
                            }, enabled = !busy, shape = SystemTokens.ShapeFull) { Text("解冻") }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { ShizukuExecutor.forceStop(ctx, selected) }
                                    onMessage(r.message)
                                }
                            }, shape = SystemTokens.ShapeFull) { Text("强停") }
                        }
                        Text("今日前台总时长 " + UsageEvidence.human(usage.totalForegroundMs)
                            + "（用量权限真实统计，作为任务验收辅助）",
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            OutlinedTextField(value = query, onValueChange = { query = it },
                placeholder = { Text("搜索应用名或包名") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeFull)
            Spacer(Modifier.height(SystemTokens.Space2))
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (apps.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(SystemTokens.Space4)) {
                        Text("正在读取已装应用…", style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = SystemTokens.Space3)) {
                        items(shown, key = { it.packageName }) { a ->
                            val checked = a.packageName in selected
                            ListItem(
                                headlineContent = { Text(a.label, maxLines = 1,
                                    color = SystemTokens.OnSurface) },
                                supportingContent = {
                                    val fg = usage.of(a.packageName)
                                    Text(a.packageName + if (fg > 0L) " · 今日 " + UsageEvidence.human(fg) else "",
                                        maxLines = 1, style = MaterialTheme.typography.bodySmall,
                                        color = SystemTokens.OnSurfaceVariant)
                                },
                                leadingContent = {
                                    Surface(shape = SystemTokens.ShapeMd,
                                        color = SystemTokens.SurfaceContainer,
                                        modifier = Modifier.size(34.dp)) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                            Text("▦", color = SystemTokens.Primary)
                                        }
                                    }
                                },
                                trailingContent = {
                                    Checkbox(checked = checked, onCheckedChange = { on ->
                                        selected = if (on) selected + a.packageName else selected - a.packageName
                                    })
                                },
                                colors = ListItemDefaults.colors(containerColor = SystemTokens.SurfaceLow),
                                modifier = Modifier.clickable {
                                    selected = if (checked) selected - a.packageName else selected + a.packageName
                                }
                            )
                        }
                    }
                }
            }
        }
        // 固定操作区（在底部导航之上）
        Column(Modifier.fillMaxWidth().padding(horizontal = SystemTokens.Space4,
            vertical = SystemTokens.Space2)) {
            Button(onClick = {
                store.saveManagedPackages(selected)
                com.yuanbao.shortrange.data.LogBook.append(ctx, "managed_list",
                    detail = "宿主确认受管名单 " + selected.size + " 个")
                com.yuanbao.shortrange.sync.LogUploadWorker.enqueue(ctx)
                onMessage("叮——已保存 " + selected.size + " 个受管应用。清单只存本机，改它不用发版。")
            }, shape = SystemTokens.ShapeFull,
                colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                    contentColor = SystemTokens.OnPrimary),
                modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("保存受管名单（" + selected.size + " 个）")
            }
        }
    }
}
