package com.privacywatchdog.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ObsidianColors {
    val Background = Color(0xFF0B0E14)
    val Card = Color(0xFF151A23)
    val CardElevated = Color(0xFF1B2230)
    val Border = Color(0xFF232A38)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Crimson = Color(0xFFEF4444)
    val ElectricBlue = Color(0xFF3B82F6)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val SecurityDarkColorScheme = darkColorScheme(
    primary = ObsidianColors.ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = ObsidianColors.Emerald,
    onSecondary = Color(0xFF022C22),
    tertiary = ObsidianColors.Amber,
    background = ObsidianColors.Background,
    onBackground = ObsidianColors.TextPrimary,
    surface = ObsidianColors.Card,
    onSurface = ObsidianColors.TextPrimary,
    surfaceVariant = ObsidianColors.CardElevated,
    onSurfaceVariant = ObsidianColors.TextSecondary,
    error = ObsidianColors.Crimson,
    onError = Color.White,
    outline = ObsidianColors.Border
)

private val SecurityTypography = Typography(
    headlineSmall = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)
)

@Composable
fun PrivacyWatchdogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SecurityDarkColorScheme,
        typography = SecurityTypography,
        content = content
    )
}
