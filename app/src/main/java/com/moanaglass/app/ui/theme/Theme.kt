package com.moanaglass.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Whisper-light dark scrim over live wallpaper for razor-sharp white text on AMOLED
val GlassScrim = Color(0x52050912)
val GlassEmerald = Color(0xFF4ADE80)
val GlassCyan = Color(0xFF38BDF8)
val GlassAmber = Color(0xFFFBBF24)
val GlassCoral = Color(0xFFFB7185)
val GlassTextPrimary = Color(0xFFF8FAFC)
val GlassTextSecondary = Color(0xB8E2E8F0)
val GlassTextMuted = Color(0x80CBD5E1)

fun scoreAccentColor(rating10: Double): Color = when {
    rating10 >= 8.5 -> GlassEmerald
    rating10 >= 7.0 -> GlassCyan
    rating10 >= 5.5 -> GlassAmber
    else -> GlassCoral
}

private val MoanaColorScheme = darkColorScheme(
    primary = GlassCyan,
    secondary = GlassEmerald,
    background = Color.Transparent,
    surface = Color.Transparent,
    onPrimary = Color(0xFF04101C),
    onBackground = GlassTextPrimary,
    onSurface = GlassTextPrimary,
)

private val MoanaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 44.sp,
        letterSpacing = (-1.5).sp,
        color = GlassTextPrimary,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        letterSpacing = (-0.4).sp,
        color = GlassTextPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = (-0.1).sp,
        color = GlassTextPrimary,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        color = GlassTextSecondary,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = GlassTextMuted,
    ),
)

@Composable
fun MoanaGlassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MoanaColorScheme,
        typography = MoanaTypography,
        content = content,
    )
}
