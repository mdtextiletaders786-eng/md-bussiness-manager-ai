package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = MdRoyalBlue,
    onPrimary = Color.White,
    primaryContainer = MdIceContainer,
    onPrimaryContainer = MdNavy,
    secondary = MdDeepHeroNavy,
    onSecondary = Color.White,
    secondaryContainer = MdSkyWaveLight,
    onSecondaryContainer = MdNavyDark,
    tertiary = MdEmerald,
    onTertiary = Color.White,
    tertiaryContainer = MdEmeraldBg,
    onTertiaryContainer = Color(0xFF064E3B),
    background = MdCoolMistBg,
    onBackground = MdNavyDark,
    surface = MdCardWhite,
    onSurface = MdNavyDark,
    surfaceVariant = Color(0xFFEDF3FD),
    onSurfaceVariant = MdTextSecondary,
    outline = MdOutline,
    error = MdCrimson,
    onError = Color.White,
    errorContainer = MdCrimsonBg,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = MdDarkPrimary,
    onPrimary = MdNavyDark,
    primaryContainer = MdDarkSurfaceVar,
    onPrimaryContainer = Color.White,
    secondary = MdDarkSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF16325C),
    onSecondaryContainer = MdSkyWaveLight,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = MdEmeraldBg,
    background = MdDarkBg,
    onBackground = Color(0xFFF1F5F9),
    surface = MdDarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = MdDarkSurfaceVar,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2D3F5E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = MdCrimsonBg
)

val MdShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MDBusinessManagerTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MdShapes,
        content = content
    )
}
