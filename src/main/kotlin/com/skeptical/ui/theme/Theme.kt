package com.skeptical.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.RiskLevel
import com.skeptical.models.TweakStatus

object SkColors {
    val Bg = Color(0xFF06050A)
    val BgPure = Color(0xFF020203)
    val Sidebar = Color(0xFF09070F)
    val Surface = Color(0xFF100E18)
    val SurfaceHigh = Color(0xFF161322)
    val SurfaceHover = Color(0xFF1C1829)
    val Border = Color(0xFF221D31)
    val BorderStrong = Color(0xFF342B4C)
    val TextPrimary = Color(0xFFF5F2FC)
    val TextSecondary = Color(0xFFA9A2BE)
    val TextMuted = Color(0xFF766F8B)
    val Accent = Color(0xFFA855F7)
    val AccentBright = Color(0xFFC991FF)
    val AccentDeep = Color(0xFF7C3AED)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
    val Info = Color(0xFF60A5FA)
    val Cyan = Color(0xFF22D3EE)
    val Rose = Color(0xFFFB7185)
}

val LocalAccent = staticCompositionLocalOf { SkColors.Accent }

data class AccentOption(val name: String, val hex: String, val color: Color)

val accentOptions = listOf(
    AccentOption("Violet", "#A855F7", Color(0xFFA855F7)),
    AccentOption("Orchid", "#D946EF", Color(0xFFD946EF)),
    AccentOption("Indigo", "#6366F1", Color(0xFF6366F1)),
    AccentOption("Azure", "#3B82F6", Color(0xFF3B82F6)),
    AccentOption("Emerald", "#10B981", Color(0xFF10B981)),
    AccentOption("Rose", "#F43F5E", Color(0xFFF43F5E)),
    AccentOption("Amber", "#F59E0B", Color(0xFFF59E0B)),
)

data class ThemeOption(val name: String, val description: String)
val themeOptions = listOf(
    ThemeOption("Obsidian Purple", "Deep black with layered purple ambience"),
    ThemeOption("Ultra Black", "Near-pure OLED black with minimal glow"),
)

fun parseHexColor(hex: String): Color? = try {
    val clean = hex.trim().removePrefix("#")
    if (clean.length == 6) Color(("FF" + clean).toLong(16)) else null
} catch (_: Throwable) { null }

fun riskColor(risk: RiskLevel): Color = when (risk) {
    RiskLevel.SAFE -> SkColors.Success
    RiskLevel.LOW -> Color(0xFF38BDF8)
    RiskLevel.MEDIUM -> SkColors.Warning
    RiskLevel.HIGH -> Color(0xFFFB923C)
    RiskLevel.EXPERIMENTAL -> SkColors.Rose
}

fun statusColor(status: TweakStatus): Color = when (status) {
    TweakStatus.APPLIED -> SkColors.Success
    TweakStatus.NOT_APPLIED -> SkColors.TextSecondary
    TweakStatus.CUSTOM -> SkColors.Warning
    TweakStatus.UNAVAILABLE -> SkColors.TextMuted
    TweakStatus.ERROR -> SkColors.Danger
    TweakStatus.UNKNOWN -> SkColors.Info
}

val CardShape = RoundedCornerShape(16.dp)
val SmallShape = RoundedCornerShape(10.dp)
val PillShape = RoundedCornerShape(50)

fun subtleBorder(alpha: Float = 1f): BorderStroke = BorderStroke(1.dp, SkColors.Border.copy(alpha = alpha))

private val baseTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.sp),
)

@Composable
fun SkepticalTheme(accent: Color, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryContainer = accent.copy(alpha = 0.22f),
        onPrimaryContainer = SkColors.TextPrimary,
        secondary = SkColors.AccentBright,
        onSecondary = SkColors.Bg,
        background = SkColors.Bg,
        onBackground = SkColors.TextPrimary,
        surface = SkColors.Surface,
        onSurface = SkColors.TextPrimary,
        surfaceVariant = SkColors.SurfaceHigh,
        onSurfaceVariant = SkColors.TextSecondary,
        outline = SkColors.BorderStrong,
        outlineVariant = SkColors.Border,
        error = SkColors.Danger,
        onError = Color.White,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(
            colorScheme = scheme,
            typography = baseTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(6.dp),
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(16.dp),
                extraLarge = RoundedCornerShape(22.dp),
            ),
            content = content,
        )
    }
}
