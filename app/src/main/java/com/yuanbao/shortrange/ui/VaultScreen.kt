package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.shortrange.data.SyncStore
import com.yuanbao.shortrange.data.VaultStore
import com.yuanbao.shortrange.engine.RewardRedeemer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 藏宝箱（ADR-0031）：宿主自己用的时间券库存。
 *
 * 造型借 Compose 官方 `Modifier.drawWithContent` 图形修饰符（`drawContent()` 后画缺口圆）
 * 与 Compose Material 3 1.5 的 Card/Badge 角色；三态分页参照微信卡包与系统屏显时间：
 * 可用 / 已用 / 过期，过期券自动沉底、不可点。
 *
 * 「使用」直接走 RewardRedeemer：验签 → 落放行窗口 → 排到期强杀；拦截闸门里也能选同一张卡。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(store: SyncStore, onPaste: () -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val refresh = rememberAppRefresh()
    var tab by remember { mutableStateOf(0) }
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(1000); nowSec = System.currentTimeMillis() / 1000 } }

    val vault = remember { VaultStore(ctx) }
    val cards = remember(refresh) { vault.cards() }
    val usable = cards.filter { it.state(nowSec) == VaultStore.State.USABLE }
    val used = cards.filter { it.state(nowSec) == VaultStore.State.USED }
    val expired = cards.filter { it.state(nowSec) == VaultStore.State.EXPIRED }
    val shown = when (tab) { 0 -> usable; 1 -> used; else -> expired }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = SystemTokens.Page,
        topBar = {
            TopAppBar(title = { Text("藏宝箱", fontWeight = FontWeight.Bold,
                color = SystemTokens.OnSurface) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SystemTokens.Page))
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(selectedTabIndex = tab, containerColor = SystemTokens.Page,
                contentColor = SystemTokens.Primary) {
                listOf("可用 " + usable.size, "已用 " + used.size, "过期 " + expired.size)
                    .forEachIndexed { i, label ->
                        Tab(selected = tab == i, onClick = { tab = i },
                            text = { Text(label, style = MaterialTheme.typography.bodyMedium) })
                    }
            }
            if (shown.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(SystemTokens.Space6),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.Inventory2, null, tint = SystemTokens.OnSurfaceVariant,
                        modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(SystemTokens.Space3))
                    Text(when (tab) { 0 -> "宝箱是空的" else -> "这里还没有卡券" },
                        style = MaterialTheme.typography.titleMedium, color = SystemTokens.OnSurface)
                    Text("系统签发的密钥可以存进来，等被拦下来再选一张。",
                        style = MaterialTheme.typography.bodySmall, color = SystemTokens.OnSurfaceVariant)
                    Spacer(Modifier.height(SystemTokens.Space4))
                    Button(onClick = onPaste, shape = SystemTokens.ShapeFull,
                        modifier = Modifier.height(48.dp)) { Text("粘贴新卡") }
                }
            } else {
                LazyColumn(Modifier.weight(1f).padding(horizontal = SystemTokens.Space4),
                    verticalArrangement = Arrangement.spacedBy(SystemTokens.Space3),
                    contentPadding = PaddingValues(vertical = SystemTokens.Space3)) {
                    items(shown, key = { it.id }) { card ->
                        CouponCard(card = card, fmt = fmt, nowSec = nowSec,
                            onUse = {
                                scope.launch {
                                    val out = RewardRedeemer.apply(ctx, vault.text(card.id))
                                    if (out.ok) vault.markUsed(card.id)
                                    onMessage(out.message)
                                }
                            },
                            onRemove = { vault.remove(card.id); onMessage("已移出藏宝箱") })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = SystemTokens.Space4,
                vertical = SystemTokens.Space2),
                horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {
                Button(onClick = onPaste, shape = SystemTokens.ShapeFull,
                    modifier = Modifier.weight(1f).height(48.dp)) { Text("粘贴新卡") }
                if (expired.isNotEmpty()) {
                    TextButton(onClick = { vault.clearExpired(); onMessage("已清理过期卡券") },
                        modifier = Modifier.height(48.dp)) { Text("清理过期", color = SystemTokens.OnSurfaceVariant) }
                }
            }
        }
    }
}

/** 券面：左右半圆缺口（drawWithContent 后画背景色圆）+ 面额 = 应用数 + 分钟。 */
private fun ContentDrawScope.drawNotches() {
    val r = 10.dp.toPx()
    drawContent()
    drawCircle(color = com.yuanbao.shortrange.ui.SystemTokens.Page,
        radius = r, center = Offset(0f, size.height / 2))
    drawCircle(color = com.yuanbao.shortrange.ui.SystemTokens.Page,
        radius = r, center = Offset(size.width, size.height / 2))
}

@Composable
private fun CouponCard(card: VaultStore.Card, fmt: SimpleDateFormat, nowSec: Long,
                       onUse: () -> Unit, onRemove: () -> Unit) {
    val usable = card.state(nowSec) == VaultStore.State.USABLE
    val mins = card.grants.firstOrNull()?.second ?: 0
    Card(shape = SystemTokens.ShapeMd,
        colors = CardDefaults.cardColors(containerColor =
            if (usable) SystemTokens.PrimaryContainer else SystemTokens.SurfaceLow),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.drawWithContent { drawNotches() }
            .padding(horizontal = SystemTokens.Space4, vertical = SystemTokens.Space3)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(card.label, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (usable) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant)
                    Text(card.grants.joinToString("、") { it.first.substringAfterLast('.') }.take(48),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (usable) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant,
                        maxLines = 1)
                }
                Spacer(Modifier.width(SystemTokens.Space2))
                Text(mins.toString() + " min",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    fontWeight = FontWeight.Bold,
                    color = if (usable) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant)
            }
            Spacer(Modifier.height(SystemTokens.Space2))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                val left = card.redeemBeforeSec - nowSec
                Text(when (card.state(nowSec)) {
                    VaultStore.State.USED -> "已使用"
                    VaultStore.State.EXPIRED -> "已过兑换期"
                    else -> "兑换截止 " + fmt.format(Date(card.redeemBeforeSec * 1000)) +
                        " · 剩 " + (left / 60 + 1) + " 分钟"
                }, style = MaterialTheme.typography.bodySmall,
                    color = if (usable) SystemTokens.OnPrimaryContainer else SystemTokens.OnSurfaceVariant)
                if (usable) {
                    Button(onClick = onUse, shape = SystemTokens.ShapeFull,
                        contentPadding = PaddingValues(horizontal = SystemTokens.Space4),
                        modifier = Modifier.height(48.dp)) { Text("使用") }
                } else {
                    TextButton(onClick = onRemove) { Text("移除", color = SystemTokens.OnSurfaceVariant) }
                }
            }
        }
    }
}
