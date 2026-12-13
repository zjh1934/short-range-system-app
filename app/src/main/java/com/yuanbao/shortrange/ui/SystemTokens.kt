package com.yuanbao.shortrange.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * 设计 token 表：来自 GitHub skill `dinoy-raj/material-3-expressive-skill` v0.2.0
 * 的「Use tokens, never raw values / shape scale / spacing / emphasis」准则。
 * 模式 = map onto their theme：不升级 compose 依赖，用现有 MaterialTheme 承载 M3E 行为。
 */
object SystemTokens {
    // 颜色角色（暗色：暖近黑 + 冷青主色；on-* 对满足 4.5:1）
    val Page = Color(0xFF0B1016)
    val SurfaceLow = Color(0xFF141C26)
    val SurfaceContainer = Color(0xFF1B2632)
    val SurfaceHigh = Color(0xFF233140)
    val Primary = Color(0xFF64D8CB)
    val OnPrimary = Color(0xFF06201D)
    val PrimaryContainer = Color(0xFF1C4A46)
    val OnPrimaryContainer = Color(0xFFB9F2EA)
    val OnSurface = Color(0xFFE4EDF2)
    val OnSurfaceVariant = Color(0xFF94A7B4)
    val Positive = Color(0xFF8CE0A9)
    val Error = Color(0xFFFFB4A8)
    val OnError = Color(0xFF3B0B06)

    // 形状尺度
    val ShapeXs = RoundedCornerShape(4.dp)
    val ShapeSm = RoundedCornerShape(8.dp)
    val ShapeMd = RoundedCornerShape(12.dp)
    val ShapeLg = RoundedCornerShape(16.dp)
    val ShapeXl = RoundedCornerShape(28.dp)
    val ShapeFull = RoundedCornerShape(50)

    // 间距
    val Space05: Dp = 2.dp
    val Space1: Dp = 4.dp
    val Space2: Dp = 8.dp
    val Space3: Dp = 12.dp
    val Space4: Dp = 16.dp
    val Space6: Dp = 24.dp
    val Space8: Dp = 32.dp
    val Space12: Dp = 48.dp

    // 强调字：一个 hero + eyebrow
    val HeroNumber = TextStyle(
        fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace
    )
    val HeroTitle = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
    val Eyebrow = TextStyle(
        fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace, color = OnSurfaceVariant
    )
}
