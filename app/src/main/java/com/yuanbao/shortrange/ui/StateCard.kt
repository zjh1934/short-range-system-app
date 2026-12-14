package com.yuanbao.shortrange.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * 结果/空状态卡（ADR-0027 从已废弃的 SystemScreen 提取）。
 * 只给「裁决」「面板未送达」等静态结论用：没有 onClick、没有可点外观，
 * 避免「静态卡做得像按钮」的假 affordance。
 */
@Composable
fun StateCard(eyebrow: String, title: String, body: String,
              containerColor: Color = SystemTokens.SurfaceHigh,
              onColor: Color = SystemTokens.OnSurface,
              modifier: Modifier = Modifier) {
    Card(shape = SystemTokens.ShapeLg,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(SystemTokens.Space4),
            verticalArrangement = Arrangement.spacedBy(SystemTokens.Space1)) {
            Text(eyebrow, style = SystemTokens.Eyebrow)
            Text(title, style = MaterialTheme.typography.titleMedium, color = onColor)
            Text(body, style = MaterialTheme.typography.bodySmall,
                color = SystemTokens.OnSurfaceVariant)
        }
    }
}

/**
 * 信息徽章（ADR-0027）：纯展示，**没有 onClick、没有可点外观**。
 * 替代 `AssistChip(onClick = {}, enabled = false)` —— 后者是「假按钮审计」第 1 条：
 * 长得像 chip 却点不动，禁用还没给原因。
 */
@Composable
fun InfoBadge(text: String, color: Color = SystemTokens.OnSurface,
              container: Color = SystemTokens.SurfaceHigh) {
    Surface(shape = SystemTokens.ShapeSm, color = container) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color,
            maxLines = 1, modifier = Modifier.padding(horizontal = SystemTokens.Space3,
                vertical = SystemTokens.Space1))
    }
}
