package com.yuanbao.shortrange.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.sync.SyncWorker
import kotlinx.coroutines.delay

/**
 * 终端绑定（ADR-0026 重写）：P0 修复 —— 旧版普通 Column 无 verticalScroll、无 bottomBar，
 * 「接收指令 / 本地日志 / 同步结果」三个控件掉到屏外点不到也拉不动（逐屏审查 5-binding.png 抓到）。
 * 现在：内容区可滚动 + 固定底栏放两个永远够得到的动作；信息分层，次要卡折叠。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BindingScreen(store: SyncStore, onBack: () -> Unit, onMessage: (String) -> Unit,
                  onOpenPermissions: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var logText by remember { mutableStateOf("") }
    var poll by remember { mutableStateOf(0) }
    val tick = rememberResumeTick()
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val bound = remember(tick, poll) { store.hasToken() }
    val mask = remember(tick, poll) { store.tokenMasked() }
    val perms = remember(tick, poll) { readPermissions(ctx) }
    val detail = remember(tick, poll) { store.lastSyncDetail() }
    val code = remember(tick, poll) { store.lastSyncCode() }
    val logMask = remember(tick, poll) { store.logTokenMasked() }
    val logTail = remember(tick, poll) { LogBook.tail(ctx, 6) }
    var diagnostics by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("终端绑定", fontWeight = FontWeight.Bold,
                color = SystemTokens.OnSurface) },
                navigationIcon = { IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回",
                        tint = SystemTokens.OnSurfaceVariant) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(SystemTokens.Page)
                .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space2),
                verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
                Button(onClick = {
                    SyncWorker.enqueue(ctx); onMessage(SystemCopy.syncRequested())
                }, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(44.dp)) { Text("接收系统指令") }
                FilledTonalButton(onClick = onOpenPermissions, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.fillMaxWidth().height(40.dp)) {
                    Text("执行端权限 " + perms.grantedCount + "/4")
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {

            // 状态：一张卡、一个状态色点，零长句
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(SystemTokens.Space4),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Surface(shape = SystemTokens.ShapeFull,
                        color = if (bound) SystemTokens.Positive else SystemTokens.OnSurfaceVariant,
                        modifier = Modifier.size(10.dp)) { }
                    Spacer(Modifier.width(SystemTokens.Space3))
                    Column(Modifier.weight(1f)) {
                        Text(if (bound) "已绑定" else "未绑定",
                            style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                        Text(mask.ifBlank { "填入只读钥匙" },
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                    }
                }
            }

            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("只读令牌") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd,
                supportingText = { Text("只授权中转仓、只能读取；不读屏幕内容。") })
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Button(onClick = {
                    if (text.isBlank()) { onMessage(SystemCopy.emptyToken()); return@Button }
                    store.saveToken(text); text = ""
                    onMessage(SystemCopy.bound(store.tokenMasked()))
                    SyncWorker.enqueue(ctx)
                }, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.weight(1f).height(44.dp)) { Text("绑定", maxLines = 1) }
                OutlinedButton(onClick = {
                    store.saveToken(""); onMessage(SystemCopy.unbound())
                }, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.weight(1f).height(44.dp)) { Text("解除", maxLines = 1) }
            }

            // 日志通道：默认折叠，不占一级信息层
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(horizontal = SystemTokens.Space4)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("日志令牌 · " + logMask, style = MaterialTheme.typography.titleSmall,
                            color = SystemTokens.OnSurface)
                        IconButton(onClick = { diagnostics = !diagnostics }) {
                            Icon(if (diagnostics) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                if (diagnostics) "收起" else "展开", tint = SystemTokens.Primary)
                        }
                    }
                    if (diagnostics) {
                        OutlinedTextField(value = logText, onValueChange = { logText = it },
                            label = { Text("只写令牌（可选）") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                            FilledTonalButton(onClick = {
                                store.saveLogToken(logText); logText = ""
                                onMessage("叮——日志通道已配置：" + store.logTokenMasked())
                                LogUploadWorker.enqueue(ctx)
                            }, shape = SystemTokens.ShapeFull,
                                modifier = Modifier.weight(1f).height(44.dp)) { Text("保存", maxLines = 1) }
                            OutlinedButton(onClick = {
                                LogUploadWorker.enqueue(ctx); onMessage("叮——日志上传请求已提交")
                            }, shape = SystemTokens.ShapeFull,
                                modifier = Modifier.weight(1f).height(44.dp)) { Text("上传", maxLines = 1) }
                        }
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text(logTail.ifBlank { "本机暂无日志" },
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                        Spacer(Modifier.height(SystemTokens.Space2))
                        Text("同步 " + code + " · " + detail.ifBlank { SystemCopy.syncResult(0) },
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemTokens.OnSurfaceVariant)
                        Spacer(Modifier.height(SystemTokens.Space2))
                    }
                }
            }
            PermissionStatusRow(perms)
        }
    }
}
