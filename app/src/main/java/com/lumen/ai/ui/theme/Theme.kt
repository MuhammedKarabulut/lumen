package com.lumen.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class LumenAccent(
    val id: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color
)

val Ink = Color(0xFF05060A)
val InkElevated = Color(0xFF0C0E16)
val TextPrimary = Color(0xFFF4F5FA)
val TextSecondary = Color(0xFF9DA3B7)
val TextMuted = Color(0xFF666C80)
val Danger = Color(0xFFFF6B81)

val Accents = listOf(
    LumenAccent("aurora", "Aurora", Color(0xFF8B7CFF), Color(0xFF2BE4C6), Color(0xFFFF7AB6)),
    LumenAccent("gunbatimi", "Gün batımı", Color(0xFFFF8A5C), Color(0xFFFFD166), Color(0xFFFF5C8A)),
    LumenAccent("okyanus", "Okyanus", Color(0xFF4D9BFF), Color(0xFF31E1C4), Color(0xFF7C9CFF)),
    LumenAccent("zumrut", "Zümrüt", Color(0xFF3DDC97), Color(0xFF9BFFB0), Color(0xFF5CE1E6)),
    LumenAccent("leylak", "Leylak", Color(0xFFB57CFF), Color(0xFFFF8AD8), Color(0xFF7C9CFF))
)

val LocalAccent = staticCompositionLocalOf { Accents.first() }

fun accentFor(id: String): LumenAccent = Accents.firstOrNull { it.id == id } ?: Accents.first()

private val LumenShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val LumenTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 27.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        letterSpacing = 1.2.sp
    )
)

@Composable
fun LumenTheme(accentId: String, content: @Composable () -> Unit) {
    val accent = accentFor(accentId)
    val scheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = Color(0xFF0A0A12),
        primaryContainer = accent.primary.copy(alpha = 0.18f),
        onPrimaryContainer = TextPrimary,
        secondary = accent.secondary,
        onSecondary = Color(0xFF06110E),
        secondaryContainer = accent.secondary.copy(alpha = 0.16f),
        onSecondaryContainer = TextPrimary,
        tertiary = accent.tertiary,
        onTertiary = Color(0xFF12040B),
        background = Ink,
        onBackground = TextPrimary,
        surface = InkElevated,
        onSurface = TextPrimary,
        surfaceVariant = Color(0xFF161927),
        onSurfaceVariant = TextSecondary,
        outline = Color(0xFF2B2F42),
        outlineVariant = Color(0xFF1C1F2D),
        error = Danger,
        onError = Color.White
    )
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(
            colorScheme = scheme,
            typography = LumenTypography,
            shapes = LumenShapes,
            content = content
        )
    }
}
