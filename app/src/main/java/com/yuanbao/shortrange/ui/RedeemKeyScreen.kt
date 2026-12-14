package com.yuanbao.shortrange.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.apps.InstalledApps
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.RewardRedeemer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 兑换页（ADR-0033 收紧）：输入框从 4–8 行压到 2–4 行，「兑换」固定在底栏永远点得到；
 * 粘贴成功立刻在输入框下方给反馈，禁用态也说明「先粘贴密钥」，不再是一块灰按钮让人以为坏了。
 * 当前放行压成一行小字，不再单独占一张卡。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedeemKeyScreen(store: SyncStore, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val refresh = rememberAppRefresh()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RedeemUi>(RedeemUi.Idle) }
    var labels by remember { mutableStateOf(emptyMap<String, String>()) }
    var pasted by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }
    LaunchedEffect(refresh) {
        labels = InstalledApps.launcherApps(ctx).associate { it.packageName to it.label }
    }
    val windows = remember(refresh, nowMs) { store.unlockWindows().filterValues { it > nowMs } }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    fun label(pkg: String) = labels[pkg] ?: pkg.substringAfterLast('.').ifBlank { pkg }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("粘贴密钥", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(SystemTokens.Page)
                .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space2)) {
                Button(onClick = {
                    busy = true; result = RedeemUi.Idle
                    scope.launch {
                        val out = RewardRedeemer.apply(ctx, text)
                        if (out.ok) { result = RedeemUi.Success(out.applied); text = ""; pasted = false }
                        else result = RedeemUi.Error(out.message)
                        onMessage(out.message)
                        busy = false
                    }
                }, enabled = text.isNotBlank() && !busy, shape = SystemTokens.ShapeFull,
                    colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                        contentColor = SystemTokens.OnPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(if (busy) "正在验证密钥…" else "兑换")
                }
                TextButton(onClick = {
                    busy = true; result = RedeemUi.Idle
                    scope.launch {
                        val out = RewardRedeemer.stash(ctx, text)
                        result = if (out.ok) RedeemUi.Info(out.message) else RedeemUi.Error(out.message)
                        if (out.ok) { text = ""; pasted = false }
                        onMessage(out.message); busy = false
                    }
                }, enabled = text.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("存入藏宝箱", color = SystemTokens.Primary)
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {

            Text("把系统给的卡粘进来", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Text("任务发布与验收在对话窗口。密钥可以立刻兑换，也可以存进藏宝箱，等拦下来再选。不联网也认。",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            OutlinedTextField(
                value = text, onValueChange = { text = it; result = RedeemUi.Idle; pasted = it.isNotBlank() },
                placeholder = { Text("SR1-… 从对话里整串复制") },
                minLines = 2, maxLines = 4, shape = SystemTokens.ShapeMd,
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    Text(if (text.isBlank()) "先粘贴密钥，下面的「兑换」才会亮起"
                         else if (pasted) "已粘贴 " + text.length + " 个字符，可兑换或存入藏宝箱"
                         else "密钥自带应用清单与时长，一把只能兑一次",
                        color = SystemTokens.OnSurfaceVariant)
                })
            Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                TextButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val t = runCatching { cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }.getOrDefault("")
                    if (t.isBlank()) onMessage("剪贴板里没有内容，先复制那串密钥")
                    else { text = t.trim(); pasted = true; result = RedeemUi.Idle
                        onMessage("叮——已粘贴 " + text.length + " 个字符") }
                }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Filled.ContentPaste, null, tint = SystemTokens.Primary)
                    Spacer(Modifier.width(SystemTokens.Space1))
                    Text("粘贴", color = SystemTokens.Primary)
                }
                TextButton(onClick = { text = ""; pasted = false; result = RedeemUi.Idle },
                    enabled = text.isNotBlank(), modifier = Modifier.height(48.dp)) {
                    Text("清空", color = SystemTokens.OnSurfaceVariant)
                }
            }

            when (val r = result) {
                is RedeemUi.Success -> ResultCard(title = "已生效", tone = SystemTokens.Positive,
                    icon = Icons.Filled.CheckCircle,
                    lines = r.applied.map { (pkg, until) ->
                        label(pkg) + " · " + ((until - nowMs) / 60_000 + 1) + " 分钟 · 到 " + fmt.format(Date(until)) })
                is RedeemUi.Error -> ResultCard(title = "兑换失败", tone = SystemTokens.Error,
                    icon = Icons.Outlined.VpnKey, lines = listOf(r.reason))
                is RedeemUi.Info -> ResultCard(title = "已存入", tone = SystemTokens.Positive,
                    icon = Icons.Filled.CheckCircle, lines = listOf(r.text))
                RedeemUi.Idle -> {}
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VpnKey, null, tint = SystemTokens.OnSurfaceVariant,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(SystemTokens.Space2))
                Text(if (windows.isEmpty()) "当前没有放行中的应用"
                     else "放行中：" + windows.entries.joinToString("、") { (pkg, until) ->
                         label(pkg) + " 剩 " + ((until - nowMs) / 60_000 + 1) + " 分钟" },
                    style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
            }
            Text("密钥由系统侧脚本签发，自带应用清单与时长；过期作废，改本机时间不认，同个应用重复兑换不叠加。",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }
    }
}

private sealed interface RedeemUi {
    data object Idle : RedeemUi
    data class Success(val applied: List<Pair<String, Long>>) : RedeemUi
    data class Info(val text: String) : RedeemUi
    data class Error(val reason: String) : RedeemUi
}

@Composable
private fun ResultCard(title: String, tone: androidx.compose.ui.graphics.Color,
                       icon: androidx.compose.ui.graphics.vector.ImageVector, lines: List<String>) {
    Card(shape = SystemTokens.ShapeMd,
        colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceHigh)) {
        Column(Modifier.padding(SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = tone, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(SystemTokens.Space1))
                Text(title, style = MaterialTheme.typography.titleSmall, color = tone)
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall,
                color = SystemTokens.OnSurface) }
        }
    }
}
