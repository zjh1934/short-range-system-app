package com.yuanbao.shortrange.ui

import android.content.ClipboardManager
import android.content.Context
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
import com.yuanbao.shortrange.data.LogBook
import com.yuanbao.shortrange.data.RefreshBus
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.engine.ClockGuard
import com.yuanbao.shortrange.verify.DeviceIdentity
import com.yuanbao.shortrange.verify.RewardKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ADR-0029 兑换页：对话窗口发奖 → 这里把密钥换成放行时长。
 * 任务发布与验收不在这台软件上；软件只管「哪个软件能用多久」。
 * 全程离线：内置公钥验签、本地窗口落库，GuardService/HandPolicy 直接执行。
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
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    // 真实倒计时：只在这屏局部每秒更新剩余时长，不做「每页 poll++ 重组」的伪实时
    LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }
    // 事件驱动加载本机候选包名与应用名（不在组合里做 IO）
    LaunchedEffect(refresh) {
        labels = InstalledApps.launcherApps(ctx).associate { it.packageName to it.label }
    }

    val windows = remember(refresh, nowMs) {
        store.unlockWindows().filterValues { it > nowMs }
    }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    fun label(pkg: String) = labels[pkg] ?: pkg.substringAfterLast('.').ifBlank { pkg }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(
                title = { Text("兑换密钥", fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface) },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3)) {

            Text("把系统给的密钥粘进来", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, color = SystemTokens.OnSurface)
            Text("任务发布与验收在对话窗口。这里只把密钥换成放行时长，不联网也能认。",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)

            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceContainer)) {
                Column(Modifier.padding(SystemTokens.Space4),
                    verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    Text("奖励密钥", style = SystemTokens.Eyebrow, color = SystemTokens.Primary)
                    OutlinedTextField(
                        value = text, onValueChange = { text = it; result = RedeemUi.Idle },
                        placeholder = { Text("SR1-… 从对话里整串复制") },
                        minLines = 4, maxLines = 8, shape = SystemTokens.ShapeMd,
                        modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                        TextButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val t = runCatching {
                                cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            }.getOrDefault("")
                            if (t.isBlank()) onMessage("剪贴板里没有内容，先复制那串密钥")
                            else { text = t.trim(); result = RedeemUi.Idle }
                        }) {
                            Icon(Icons.Filled.ContentPaste, null, tint = SystemTokens.Primary)
                            Spacer(Modifier.width(SystemTokens.Space1))
                            Text("粘贴", color = SystemTokens.Primary)
                        }
                        TextButton(onClick = { text = ""; result = RedeemUi.Idle },
                            enabled = text.isNotBlank()) { Text("清空", color = SystemTokens.OnSurfaceVariant) }
                    }
                    Button(
                        onClick = {
                            busy = true; result = RedeemUi.Idle
                            scope.launch {
                                val apps = labels.keys.toSet() + store.managedPackages() + store.lastKnownManaged()
                                val r = RewardKey.redeem(
                                    text = text, nowSec = System.currentTimeMillis() / 1000,
                                    knownPackages = apps,
                                    deviceFingerprint = DeviceIdentity.hash(ctx).take(16),
                                    seenNonces = store.redeemedNonces(),
                                    clockSkew = ClockGuard.check(ctx))
                                if (r is RewardKey.Result.Success) {
                                    val applied = store.applyReward(
                                        r.grants.map { it.packageName to it.minutes }, r.nonceHex, r.keyId)
                                    LogBook.append(ctx, "reward_redeem",
                                        detail = "密钥 " + r.keyId + " 放行 " +
                                            r.grants.joinToString("、") { it.packageName + " " + it.minutes + " 分钟" },
                                        code = 200)
                                    // ADR-0030：兑换窗口并入单调钟到期结算，用户停留不动也会到点强杀
                                    com.yuanbao.shortrange.engine.EngineActions.onRewardApplied(ctx, applied)
                                    RefreshBus.bump()
                                    result = RedeemUi.Success(applied)
                                    text = ""
                                    onMessage("叮——已放行 " + r.grants.size + " 个应用，到点自动回封")
                                } else {
                                    result = RedeemUi.Error((r as RewardKey.Result.Failure).reason)
                                    LogBook.append(ctx, "reward_reject",
                                        detail = "密钥被拒绝：" + (r as RewardKey.Result.Failure).reason, code = 422)
                                }
                                busy = false
                            }
                        },
                        enabled = text.isNotBlank() && !busy,
                        shape = SystemTokens.ShapeFull,
                        colors = ButtonDefaults.buttonColors(containerColor = SystemTokens.Primary,
                            contentColor = SystemTokens.OnPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(if (busy) "正在验证密钥…" else "兑换")
                    }
                    // 内联结果：成功/失败都在触发处可见，不靠一句 Snackbar 打发
                    when (val r = result) {
                        is RedeemUi.Success -> ResultCard(
                            title = "已生效", tone = SystemTokens.Positive,
                            icon = Icons.Filled.CheckCircle,
                            lines = r.applied.map { (pkg, until) ->
                                label(pkg) + " · " + ((until - nowMs) / 60_000 + 1) + " 分钟 · 到 " + fmt.format(Date(until))
                            })
                        is RedeemUi.Error -> ResultCard(title = "兑换失败", tone = SystemTokens.Error,
                            icon = Icons.Outlined.VpnKey, lines = listOf(r.reason))
                        RedeemUi.Idle -> {}
                    }
                }
            }

            // 当前放行状态：软件真正管住的那部分，一眼看完
            Card(shape = SystemTokens.ShapeLg,
                colors = CardDefaults.cardColors(containerColor = SystemTokens.SurfaceLow)) {
                Column(Modifier.padding(SystemTokens.Space4),
                    verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                    Text("当前放行", style = SystemTokens.Eyebrow)
                    if (windows.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.VpnKey, null, tint = SystemTokens.OnSurfaceVariant,
                                modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(SystemTokens.Space2))
                            Text("现在没有放行中的应用", style = MaterialTheme.typography.bodyMedium,
                                color = SystemTokens.OnSurfaceVariant)
                        }
                    } else {
                        windows.entries.sortedBy { it.key }.forEach { (pkg, until) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)) {
                                    Surface(shape = SystemTokens.ShapeFull, color = SystemTokens.Positive,
                                        modifier = Modifier.size(8.dp)) { }
                                    Spacer(Modifier.width(SystemTokens.Space2))
                                    Text(label(pkg), style = MaterialTheme.typography.bodyMedium,
                                        color = SystemTokens.OnSurface, maxLines = 1)
                                }
                                InfoBadge("剩 " + ((until - nowMs) / 60_000 + 1) + " 分钟",
                                    SystemTokens.Positive)
                            }
                        }
                    }
                }
            }

            Text("密钥由系统侧脚本签发，自带应用清单与时长；一把只能兑一次，过期作废，改本机时间不认。同个应用重复兑换不会叠加时长。",
                style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
        }
    }
}

private sealed interface RedeemUi {
    data object Idle : RedeemUi
    data class Success(val applied: List<Pair<String, Long>>) : RedeemUi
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
