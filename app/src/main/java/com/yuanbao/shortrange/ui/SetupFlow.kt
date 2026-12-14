package com.yuanbao.shortrange.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.sync.SyncWorker

/**
 * 三步首次引导（ADR-0020 / ADR-0021 纠偏）。
 * ADR-0021 真机教训：内容区必须 verticalScroll，主操作必须固定在 bottomBar，
 * 否则第 4 张权限卡与「继续下一步」会掉出屏幕且拉不动 —— 宿主直接卡死在引导里。
 * 视觉以 docs/ui-preview/setup-step2.html 预览稿为准：紧凑行、小圆角、一屏看全 4 项。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupFlow(store: SyncStore, step: Int, onStep: (Int) -> Unit,
              onFinish: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    var tokenText by remember { mutableStateOf("") }
    val refresh = rememberAppRefresh()
    val perms = remember(refresh) { readPermissions(ctx) }
    val bound = remember(refresh) { store.hasToken() }
    val code = remember(refresh) { store.lastSyncCode() }
    val detail = remember(refresh) { store.lastSyncDetail() }

    // ADR-0032：步骤由 Activity 层的 NavState 统一持有，返回键由 NavRouter.back 逐层回退，
    // 引导页不再自己注册/遗漏返回处理（之前按返回会直接退出）。
    fun goto(n: Int) { onStep(n); store.saveSetupStep(n) }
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
    fun saveTokenAndNext() {
        if (tokenText.isBlank() && !bound) { onMessage(SystemCopy.emptyToken()); return }
        if (tokenText.isNotBlank()) store.saveToken(tokenText)
        tokenText = ""
        onMessage(SystemCopy.bound(store.tokenMasked()))
        LogBook.append(ctx, "setup", detail = "STEP1 只读钥匙已保存")
        goto(2)
    }

    val shownStep = step.coerceIn(1, 3)
    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            Column(Modifier.fillMaxWidth().padding(horizontal = SystemTokens.Space4,
                vertical = SystemTokens.Space2)) {
                TopAppBar(title = { Text("系统绑定", fontWeight = FontWeight.Bold,
                    color = SystemTokens.OnSurface) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page),
                    modifier = Modifier.height(48.dp))
                Text("第 " + shownStep + " 步 / 共 3 步", style = SystemTokens.Eyebrow)
                LinearProgressIndicator(
                    progress = { shownStep.toFloat() / 3f },
                    modifier = Modifier.fillMaxWidth().padding(top = SystemTokens.Space2),
                    color = SystemTokens.Primary, trackColor = SystemTokens.SurfaceHigh)
            }
        },
        bottomBar = {
            // 主操作永远固定在底栏：内容再长也点得到（ADR-0021）
            Column(Modifier.fillMaxWidth().background(SystemTokens.Page)
                .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space2)) {
                val label = when (step) {
                    0 -> "开始设置"
                    1 -> if (bound) "继续下一步" else "保存并继续"
                    2 -> "继续下一步"
                    else -> "完成设置，进入面板"
                }
                Button(onClick = {
                    when (step) {
                        0 -> goto(1)
                        1 -> saveTokenAndNext()
                        2 -> goto(3)
                        else -> finish()
                    }
                }, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(label) }
                TextButton(onClick = { skip() }, modifier = Modifier.fillMaxWidth()) {
                    Text("稍后设置", color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
    ) { pad ->
        // 可滚动是硬约束：任何一屏放不下的内容都必须能拉到底
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
            when (step) {
                0 -> CompactHero("系统绑定", "叮——系统绑定开始", SystemCopy.setupWelcome())
                1 -> TokenStep(store = store, bound = bound, text = tokenText,
                    onText = { tokenText = it })
                2 -> PermissionStep(perms = perms, onMessage = onMessage)
                else -> ReceiveStep(code = code, detail = detail, onMessage = onMessage,
                    onReceive = { SyncWorker.enqueue(ctx) })
            }
        }
    }
}

/** 紧凑 hero：不再用 Space6 + headlineSmall 把一屏吃掉（对齐预览稿 16dp 圆角 / titleLarge）。 */
@Composable
private fun CompactHero(eyebrow: String, title: String, body: String) {
    Card(shape = SystemTokens.ShapeLg,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth().height(4.dp).background(SystemTokens.Primary))
            Column(Modifier.padding(SystemTokens.Space4)) {
                Text(eyebrow, style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = SystemTokens.OnSurface, modifier = Modifier.padding(vertical = SystemTokens.Space1))
                Text(body, style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TokenStep(store: SyncStore, bound: Boolean, text: String, onText: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        CompactHero("第 1 步 · 只读钥匙", "把钥匙交给终端", SystemCopy.setupWhyToken())
        if (bound) {
            Card(shape = SystemTokens.ShapeMd,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SystemTokens.Space3)) {
                    Text("已绑定 · " + store.tokenMasked(), style = MaterialTheme.typography.bodyMedium,
                        color = SystemTokens.Primary)
                    Text("这把钥匙可以随时更换。", style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
        OutlinedTextField(value = text, onValueChange = onText,
            label = { Text("只读令牌") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(), shape = SystemTokens.ShapeMd)
        Text("钥匙不对也没关系，回到这一步重填就行。", style = MaterialTheme.typography.bodySmall,
            color = SystemTokens.OnSurfaceVariant)
    }
}

@Composable
private fun PermissionStep(perms: PermissionSnapshot, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        CompactHero("STEP 2 · 执行端权限", "让系统管得住", SystemCopy.setupWhyPermission())
        Card(shape = SystemTokens.ShapeMd,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(SystemTokens.Space3)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("已授权", style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.OnSurfaceVariant)
                    Text(perms.grantedCount.toString() + " / 4", style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.Primary)
                }
                LinearProgressIndicator(progress = { perms.grantedCount / 4f },
                    modifier = Modifier.fillMaxWidth().padding(top = SystemTokens.Space2),
                    color = SystemTokens.Primary, trackColor = SystemTokens.SurfaceHigh)
            }
        }
        // 4 项紧凑行：每行 62dp，一屏全可见；说明单行不换行，状态用文字不靠颜色
        val names = listOf("无障碍服务", "悬浮窗", "使用情况访问", "通知")
        val oks = listOf(perms.accessibility, perms.overlay, perms.usage, perms.notifications)
        val why = listOf("识别正在打开的应用，才能拦下娱乐软件", "拦截时盖一层提示，告诉你该做什么",
            "统计使用时长，作为验收辅助", "任务发布与裁决时提醒你一声")
        val actions = listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS,
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Settings.ACTION_USAGE_ACCESS_SETTINGS,
            Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        names.forEachIndexed { i, name ->
            PermissionRow(name = name, ok = oks[i], why = why[i],
                onOpen = {
                    runCatching { ctx.startActivity(Intent(actions[i]).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    onMessage("去系统设置开启「" + name + "」，回来会自动打勾。")
                })
        }
        // ADR-0031 自用模式：进阶硬锁状态单独一行，不计入 4 项最低配置
        val shizuku = com.yuanbao.shortrange.engine.ShizukuBackend.state(ctx)
        val shizukuLabel = when (shizuku) {
            com.yuanbao.shortrange.engine.ShizukuBackend.State.READY -> "已就绪"
            com.yuanbao.shortrange.engine.ShizukuBackend.State.PERMISSION_REQUIRED -> "待授权"
            com.yuanbao.shortrange.engine.ShizukuBackend.State.NOT_RUNNING -> "服务未启动"
            else -> "未安装"
        }
        Surface(shape = SystemTokens.ShapeMd, color = SystemTokens.SurfaceLow,
            modifier = Modifier.fillMaxWidth().height(70.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = SystemTokens.Space3),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("进阶 · Shizuku 硬锁", style = MaterialTheme.typography.bodyLarge,
                        color = SystemTokens.OnSurface, maxLines = 1)
                    Text("到点强杀、隐藏图标，可选但更硬", style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.OnSurfaceVariant, maxLines = 1)
                }
                Spacer(Modifier.width(SystemTokens.Space2))
                if (shizuku == com.yuanbao.shortrange.engine.ShizukuBackend.State.READY) {
                    Text("已获取", style = MaterialTheme.typography.bodySmall,
                        color = SystemTokens.Primary, maxLines = 1)
                } else {
                    Button(onClick = {
                        com.yuanbao.shortrange.engine.ShizukuBackend.requestPermission(ctx)
                        onMessage("去 Shizuku 里启动服务并授权，回来会自动打勾。")
                    }, shape = SystemTokens.ShapeFull,
                        contentPadding = PaddingValues(horizontal = SystemTokens.Space3),
                        modifier = Modifier.height(48.dp)) {
                        Text(shizukuLabel, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Text("从系统设置返回会自动刷新，不用重启。", style = MaterialTheme.typography.bodySmall,
            color = SystemTokens.OnSurfaceVariant)
    }
}

@Composable
private fun PermissionRow(name: String, ok: Boolean, why: String, onOpen: () -> Unit) {
    Surface(shape = SystemTokens.ShapeMd,
        color = if (ok) SystemTokens.PrimaryContainer else SystemTokens.SurfaceLow,
        modifier = Modifier.fillMaxWidth().height(70.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = SystemTokens.Space3),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurface,
                    maxLines = 1)
                Text(why, style = MaterialTheme.typography.bodySmall,
                    color = if (ok) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(SystemTokens.Space2))
            if (ok) {
                Text("已获取", style = MaterialTheme.typography.bodySmall,
                    color = SystemTokens.Primary, maxLines = 1)
            } else {
                Button(onClick = onOpen, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    contentPadding = PaddingValues(horizontal = SystemTokens.Space3),
                    modifier = Modifier.height(48.dp)) { Text("去开启", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun ReceiveStep(code: Int, detail: String, onMessage: (String) -> Unit, onReceive: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
        CompactHero("第 3 步 · 接收指令", "把系统叫醒",
            "点一下，系统会把第一条任务公告和 HTML 面板送到你手机。这一步做完，绑定就结束了。")
        Card(shape = SystemTokens.ShapeMd,
            colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(SystemTokens.Space3)) {
                Text("接收结果", style = SystemTokens.Eyebrow)
                Text(detail.ifBlank { SystemCopy.syncResult(0) },
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurface)
                if (code == 401 || code == 404) {
                    Text("多半是令牌不对。回到第 1 步重新填一次即可。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                }
            }
        }
        FilledTonalButton(onClick = { onReceive(); onMessage(SystemCopy.syncRequested()) },
            shape = SystemTokens.ShapeFull, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("接收系统指令")
        }
    }
}
