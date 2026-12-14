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
 * 设计 token 表（ADR-0023 重做）。
 * 旧版大面积墨绿 PrimaryContainer 被用户明确判定「丑的一批」→ 换成 M3 暗色蓝调：
 * 中性近黑底 + 5 级 surfaceContainer + 单一亮蓝 primary（只给一两个该点的东西）。
 * 角色与 on 角色成对，组件引用角色不写死十六进制（M3 color roles 准则）。
 */
object SystemTokens {
    // 颜色角色：暗色蓝调，无墨绿
    val Page = Color(0xFF0F131A)
    val SurfaceLow = Color(0xFF191F28)
    val SurfaceContainer = Color(0xFF222A36)
    val SurfaceHigh = Color(0xFF2C3644)
    val Primary = Color(0xFFA9C7FF)
    val OnPrimary = Color(0xFF0A2347)
    val PrimaryContainer = Color(0xFF284160)
    val OnPrimaryContainer = Color(0xFFDAE6FF)
    val OnSurface = Color(0xFFE8EDF5)
    val OnSurfaceVariant = Color(0xFF9AA6B8)
    val Positive = Color(0xFF8FD9A8)
    val Error = Color(0xFFFFB4A8)
    val OnError = Color(0xFF3B0B06)
    val Tertiary = Color(0xFFC9B6FF)
    val OnTertiary = Color(0xFF33204F)
    val TertiaryContainer = Color(0xFF453563)
    val OnTertiaryContainer = Color(0xFFE9DDFF)
    val Outline = Color(0xFF8C93A3)
    val OutlineVariant = Color(0xFF3B4453)
    val SurfaceLowest = Color(0xFF0B0F15)
    val SurfaceHighest = Color(0xFF394354)

    // 形状尺度
    val ShapeXs = RoundedCornerShape(4.dp)
    val ShapeSm = RoundedCornerShape(8.dp)
    val ShapeMd = RoundedCornerShape(12.dp)
    val ShapeLg = RoundedCornerShape(16.dp)
    val ShapeXl = RoundedCornerShape(28.dp)
    val ShapeFull = RoundedCornerShape(50)

    // 间距（8dp 体系）
    val Space1: Dp = 4.dp
    val Space2: Dp = 8.dp
    val Space3: Dp = 12.dp
    val Space4: Dp = 16.dp
    val Space6: Dp = 24.dp
    val Space8: Dp = 32.dp
    val Space12: Dp = 48.dp
    // 官方 Shape 刻度补充：底部弹窗 / hero 计时卡
    val ShapeHero = RoundedCornerShape(32.dp)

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
