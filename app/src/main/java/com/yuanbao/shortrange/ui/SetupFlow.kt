package com.yuanbao.shortrange.ui

import android.content.Intent
import android.provider.Settings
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
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker
import kotlinx.coroutines.delay

/**
 * 三步首次引导（ADR-0020）：首启不再把 401/OFFLINE 仪表盘甩给宿主。
 * 对齐 2026 资料：2-3 步、每屏单一主按钮、Step X of N + LinearProgressIndicator、
 * 系统弹窗前的 primer、ON_RESUME 回填、可跳过可续、完成后不再反复弹。
 * 用现有 material3 组件实现，不引第三方 UI 依赖。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupFlow(store: SyncStore, onFinish: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableStateOf(store.setupStep()) }
    val tick = rememberResumeTick()
    var poll by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); poll++ } }
    val perms = remember(tick, poll) { readPermissions(ctx) }
    val bound = remember(tick, poll) { store.hasToken() }
    val code = remember(tick, poll) { store.lastSyncCode() }
    val detail = remember(tick, poll) { store.lastSyncDetail() }

    fun goto(n: Int) { step = n; store.saveSetupStep(n) }
    fun finish() {
        store.markSetupDone(); store.clearSetupSkipped()
        LogBook.append(ctx, "setup", detail = "首次引导完成")
        onMessage(SystemCopy.setupDone())
        onFinish()
    }
    fun skip() {
        store.markSetupSkipped()
        LogBook.append(ctx, "setup", detail = "宿主选择稍后设置")
        onFinish()
    }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("系统绑定", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {
            // 进度：第 X 步 / 共 3 步（欢迎页是过渡页，实际动作 3 步）
            val shownStep = step.coerceIn(1, 3)
            Text("第 " + shownStep + " 步 / 共 3 步", style = SystemTokens.Eyebrow)
            LinearProgressIndicator(
                progress = { (shownStep - 1).coerceAtLeast(1).toFloat() / 3f },
                modifier = Modifier.fillMaxWidth(), color = SystemTokens.Primary,
                trackColor = SystemTokens.SurfaceHigh
            )
            Spacer(Modifier.height(SystemTokens.Space2))

            when (step) {
                0 -> WelcomeStep(onStart = { goto(1) }, onSkip = { skip() })
                1 -> TokenStep(store = store, bound = bound, onMessage = onMessage,
                    onNext = { goto(2) }, onSkip = { skip() })
                2 -> PermissionStep(perms = perms, onMessage = onMessage,
                    onNext = { goto(3) }, onSkip = { skip() })
                else -> ReceiveStep(store = store, code = code, detail = detail,
                    onMessage = onMessage, onReceive = { SyncWorker.enqueue(ctx) },
                    onFinish = { finish() }, onSkip = { skip() })
            }
        }
    }
}

@Composable
private fun StepHero(eyebrow: String, title: String, body: String) {
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.PrimaryContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space6)) {
            Text(eyebrow, style = SystemTokens.Eyebrow, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(title, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnPrimaryContainer)
            Spacer(Modifier.height(SystemTokens.Space3))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnPrimaryContainer)
        }
    }
}

@Composable
private fun WelcomeStep(onStart: () -> Unit, onSkip: () -> Unit) {
    StepHero("SYSTEM BINDING", "叮——系统绑定开始", SystemCopy.setupWelcome())
    Button(onClick = onStart, shape = SystemTokens.ShapeFull,
        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("开始设置") }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("稍后设置") }
}

@Composable
private fun TokenStep(store: SyncStore, bound: Boolean, onMessage: (String) -> Unit,
                      onNext: () -> Unit, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    StepHero("STEP 1 · 只读钥匙", "把钥匙交给终端", SystemCopy.setupWhyToken())
    if (bound) {
        Card(shape = SystemTokens.ShapeXl,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(SystemTokens.Space4)) {
                Text("已绑定 · " + store.tokenMasked(), style = MaterialTheme.typography.titleMedium,
                    color = SystemTokens.Primary)
                Text("这把钥匙可以随时更换。", style = MaterialTheme.typography.bodySmall,
                    color = SystemTokens.OnSurfaceVariant)
            }
        }
    }
    OutlinedTextField(
        value = text, onValueChange = { text = it },
        label = { Text("只读令牌") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd
    )
    Button(onClick = {
        if (text.isBlank() && !bound) { onMessage(SystemCopy.emptyToken()); return@Button }
        if (text.isNotBlank()) store.saveToken(text)
        text = ""
        onMessage(SystemCopy.bound(store.tokenMasked()))
        LogBook.append(ctx, "setup", detail = "STEP1 只读钥匙已保存")
        onNext()
    }, shape = SystemTokens.ShapeFull,
        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
        modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text(if (bound) "继续下一步" else "保存并继续")
    }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("稍后设置") }
}

@Composable
private fun PermissionStep(perms: PermissionSnapshot, onMessage: (String) -> Unit,
                           onNext: () -> Unit, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    StepHero("STEP 2 · 执行端权限", "让系统管得住", SystemCopy.setupWhyPermission())
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("已授权 " + perms.grantedCount + " / 4", style = SystemTokens.Eyebrow)
            Spacer(Modifier.height(SystemTokens.Space2))
            LinearProgressIndicator(progress = { perms.grantedCount / 4f },
                modifier = Modifier.fillMaxWidth(), color = SystemTokens.Primary,
                trackColor = SystemTokens.SurfaceHigh)
        }
    }
    // primer 卡：先说「为什么需要」，再给「去开启」单按钮（系统设置页），已获取则打勾
    val items = listOf(
        Triple("无障碍服务", perms.accessibility, Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Triple("悬浮窗", perms.overlay, Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        Triple("使用情况访问", perms.usage, Settings.ACTION_USAGE_ACCESS_SETTINGS),
        Triple("通知", perms.notifications, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    )
    val why = listOf(
        "识别你正在打开哪个应用，才能在娱乐软件前拦下来。",
        "拦截时盖一层系统提示，告诉你该做什么。",
        "统计应用使用时长，作为任务验收的辅助材料。",
        "任务发布与裁决时给你「叮——」一声提醒。"
    )
    items.forEachIndexed { i, (name, ok, action) ->
        Card(shape = SystemTokens.ShapeXl,
            colors = CardDefaults.cardColors(containerColor = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceLow),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(SystemTokens.Space4)) {
                Text(name + if (ok) " · 已获取" else " · 未获取",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface)
                Spacer(Modifier.height(SystemTokens.Space1))
                Text(why[i], style = MaterialTheme.typography.bodySmall,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant)
                if (!ok) {
                    Spacer(Modifier.height(SystemTokens.Space2))
                    FilledTonalButton(onClick = {
                        runCatching {
                            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        onMessage("去系统设置开启「" + name + "」，回来会自动打勾。")
                    }, shape = SystemTokens.ShapeFull, modifier = Modifier.height(48.dp)) {
                        Text("去开启")
                    }
                }
            }
        }
    }
    Button(onClick = { onMessage(SystemCopy.continueSetup()); onNext() }, shape = SystemTokens.ShapeFull,
        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("继续下一步") }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("稍后设置") }
}

@Composable
private fun ReceiveStep(store: SyncStore, code: Int, detail: String, onMessage: (String) -> Unit,
                        onReceive: () -> Unit, onFinish: () -> Unit, onSkip: () -> Unit) {
    StepHero("STEP 3 · 接收指令", "把系统叫醒", "点一下，系统会把第一条任务公告和 HTML 面板送到你手机。这一步做完，绑定就结束了。")
    Card(shape = SystemTokens.ShapeXl,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4)) {
            Text("接收结果", style = SystemTokens.Eyebrow)
            Spacer(Modifier.height(SystemTokens.Space2))
            Text(detail.ifBlank { SystemCopy.syncResult(0) },
                style = MaterialTheme.typography.bodyMedium, color = SystemTokens.OnSurface)
            if (code == 401 || code == 404) {
                Spacer(Modifier.height(SystemTokens.Space2))
                Text("多半是令牌不对。回到第 1 步重新填一次即可。",
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            }
        }
    }
    Button(onClick = { onReceive(); onMessage(SystemCopy.syncRequested()) }, shape = SystemTokens.ShapeFull,
        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary, contentColor = SystemTokens.OnPrimary),
        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("接收系统指令") }
    Button(onClick = onFinish, shape = SystemTokens.ShapeFull,
        modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("完成设置，进入面板") }
    TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("稍后设置") }
}
