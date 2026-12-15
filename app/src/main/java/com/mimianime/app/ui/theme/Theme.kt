package com.mimianime.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object MimiColors {
    val Background = Color(0xFF0E0912)
    val Surface = Color(0xFF17111D)
    val SurfaceElevated = Color(0xFF21182A)
    val Border = Color(0xFF2D2138)
    val Pink = Color(0xFFF43F9D)
    val PinkSoft = Color(0xFFFF79C0)
    val Violet = Color(0xFFA855F7)
    val Cyan = Color(0xFF38BDF8)
    val Gold = Color(0xFFFBBF24)
    val Green = Color(0xFF22C55E)
    val Red = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF4EDF4)
    val TextMuted = Color(0xFF9E8DA6)
}

private val MimiDarkScheme = darkColorScheme(
    primary = MimiColors.Pink,
    onPrimary = Color(0xFF1C0412),
    primaryContainer = Color(0xFF4A1233),
    onPrimaryContainer = MimiColors.PinkSoft,
    secondary = MimiColors.Violet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2E1B47),
    onSecondaryContainer = Color(0xFFE9D5FF),
    tertiary = MimiColors.Cyan,
    background = MimiColors.Background,
    onBackground = MimiColors.TextPrimary,
    surface = MimiColors.Surface,
    onSurface = MimiColors.TextPrimary,
    surfaceVariant = MimiColors.SurfaceElevated,
    onSurfaceVariant = MimiColors.TextMuted,
    outline = MimiColors.Border,
    error = MimiColors.Red
)

private val MimiTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        letterSpacing = (-0.3).sp,
        color = MimiColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        color = MimiColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = MimiColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MimiColors.TextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        color = MimiColors.TextMuted
    )
)

@Composable
fun MimiAnimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MimiDarkScheme,
        typography = MimiTypography,
        content = content
    )
}
