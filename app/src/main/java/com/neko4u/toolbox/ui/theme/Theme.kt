package com.neko4u.toolbox.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 色板对齐服务端 docs/THEME.md（主色 #2b7de9，浅底 #f5f8ff，卡片 #ffffff）
object ToolboxColors {
    val Accent = Color(0xFF2B7DE9)
    val AccentHover = Color(0xFF1A6AD4)
    val AccentActive = Color(0xFF155DC0)
    val AccentLight = Color(0xFFE8F1FE)
    val AccentLine = Color(0xFFB9D4FB)
    val BgPrimary = Color(0xFFFFFFFF)
    val BgSecondary = Color(0xFFF5F8FF)
    val BgTertiary = Color(0xFFE8F0FE)
    val TextPrimary = Color(0xFF1A1A2E)
    val TextSecondary = Color(0xFF5F6B7A)
    val TextMuted = Color(0xFFA0AFC2)
    val Border = Color(0xFFD0D7E2)
    val BorderSoft = Color(0xFFE6ECF5)
    val Success = Color(0xFF2F9E63)
    val Danger = Color(0xFFE5534B)
    val DangerSoft = Color(0xFFFFE3E3)
    val Warning = Color(0xFFD9822B)
}

private val LightColors = lightColorScheme(
    primary = ToolboxColors.Accent,
    onPrimary = Color.White,
    secondary = ToolboxColors.AccentHover,
    onSecondary = Color.White,
    background = ToolboxColors.BgSecondary,
    onBackground = ToolboxColors.TextPrimary,
    surface = ToolboxColors.BgPrimary,
    onSurface = ToolboxColors.TextPrimary,
    surfaceVariant = ToolboxColors.BgTertiary,
    onSurfaceVariant = ToolboxColors.TextSecondary,
    outline = ToolboxColors.Border,
    outlineVariant = ToolboxColors.BorderSoft,
    error = ToolboxColors.Danger,
    onError = Color.White,
    errorContainer = ToolboxColors.DangerSoft,
    onErrorContainer = ToolboxColors.Danger,
)

private val ToolboxShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(999.dp),
)

private val ToolboxTypography = Typography(
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        shapes = ToolboxShapes,
        typography = ToolboxTypography,
        content = content,
    )
}
