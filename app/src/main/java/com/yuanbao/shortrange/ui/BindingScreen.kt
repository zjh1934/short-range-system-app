package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker
import com.yuanbao.shortrange.sync.LogUploadWorker
import com.yuanbao.shortrange.data.LogBook
import kotlinx.coroutines.delay

/** 「终端绑定」屏：填令牌 → 开权限 → 接收指令，一条能走通的真机路径（ADR-0016）。 */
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

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("终端绑定", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {
            Text("SYSTEM BINDING", style = SystemTokens.Eyebrow)
            StateCard(eyebrow = if (bound) "BOUND" else "NOT BOUND",
                title = if (bound) "叮——系统终端已绑定" else "叮——系统终端尚未绑定",
                body = if (bound) "令牌 $mask。名单确认前不会封禁任何应用。"
                       else "填入只读令牌，系统才会把任务公告下发到这块面板。未绑定时不会拦截任何应用。",
                containerColor = if (bound) SystemTokens.PrimaryContainer else SystemTokens.SurfaceHigh,
                onColor = if (bound) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)

            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("只读令牌（仅授权中转仓 · Contents: read）") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd
            )
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Button(onClick = {
                    if (text.isBlank()) { onMessage(SystemCopy.emptyToken()); return@Button }
                    store.saveToken(text); text = ""
                    onMessage(SystemCopy.bound(store.tokenMasked()))
                    SyncWorker.enqueue(ctx)
                }, shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) { Text("绑定系统令牌") }
                OutlinedButton(onClick = {
                    store.saveToken(""); onMessage(SystemCopy.unbound())
                }, shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) { Text("解除绑定") }
            }

            Card(shape = SystemTokens.ShapeXl,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("LOG CHANNEL · $logMask", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text("日志令牌只写中转仓 logs/；不填则日志仅存本机。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    OutlinedTextField(value = logText, onValueChange = { logText = it },
                        label = { Text("日志令牌（可选，仅中转仓 Contents: write）") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        FilledTonalButton(onClick = {
                            store.saveLogToken(logText); logText = ""
                            onMessage("叮——日志通道已配置：" + store.logTokenMasked())
                            LogUploadWorker.enqueue(ctx)
                        }, shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) { Text("保存日志令牌") }
                        OutlinedButton(onClick = {
                            LogUploadWorker.enqueue(ctx); onMessage("叮——日志上传请求已提交")
                        }, shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) { Text("立即上传") }
                    }
                }
            }

            PermissionStatusRow(perms)
            FilledTonalButton(onClick = onOpenPermissions, shape = SystemTokens.ShapeFull,
                modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("去开启权限（${perms.grantedCount}/4 已获取）") }

            Button(onClick = {
                SyncWorker.enqueue(ctx); onMessage(SystemCopy.syncRequested())
            }, shape = SystemTokens.ShapeFull, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("立即接收系统指令")
            }
            Card(shape = SystemTokens.ShapeXl,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("LOCAL LOG · 最近几条", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text(logTail.ifBlank { "暂无日志" }, style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.OnSurfaceVariant)
                }
            }

            Card(shape = SystemTokens.ShapeXl,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space4)) {
                    Text("SYNC RESULT · $code", style = SystemTokens.Eyebrow)
                    Spacer(Modifier.height(SystemTokens.Space2))
                    Text(detail.ifBlank { SystemCopy.syncResult(0) },
                        style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurface)
                }
            }
        }
    }
}
