package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuanbao.shortrange.data.Snapshot
import com.yuanbao.shortrange.data.SyncStore

/** 系统终端风 UI：低密度、大字、单一强调色。借鉴 Ascend 的 SystemComponents / Brig 的 M3 锁屏思路。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemScreen(store: SyncStore, onSync: () -> Unit, onOpenApps: () -> Unit) {
    val snap: Snapshot? = store.snapshot()
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("短距离系统", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B1016), titleContentColor = Color(0xFF64D8CB)))
        },
        containerColor = Color(0xFF0B1016)
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("版本 v${store.version()} · ETag ${store.etag().take(12)} · 上次同步码 ${store.lastSyncCode()}",
                    color = Color(0xFF7A8A99), fontSize = 12.sp)
            }
            val active = snap?.tasks?.filter { it.status == "issued" || it.status == "in_progress" }.orEmpty()
            if (active.isEmpty()) {
                item { SystemCard("当前无进行中任务", "等待系统发布任务。") }
            } else {
                items(active) { t ->
                    SystemCard(t.title, "截止 ${t.deadline} · 证据 ${t.evidence.joinToString("/")}\n状态 ${t.status}")
                }
            }
            snap?.reviews?.lastOrNull()?.let { r ->
                item { SystemCard(if (r.result == "approved") "验收通过" else "验收驳回", "${r.taskId}：${r.reason}") }
            }
            snap?.unlocks?.lastOrNull()?.let { u ->
                item { SystemCard("解锁指令待验签", "${u.id} 至 ${u.until}（阶段 3 前不放行）") }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onSync) { Text("立即同步") }
                    OutlinedButton(onClick = onOpenApps) { Text("已装应用") }
                }
            }
            item {
                Text("锁策略：${snap?.lockPolicy?.mode ?: "未知"} · 受管包 ${snap?.lockPolicy?.packages?.size ?: 0} 个",
                    color = Color(0xFF7A8A99), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SystemCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF141C26)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(title, color = Color(0xFF64D8CB), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(body, color = Color(0xFFD6E2EA), fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}
