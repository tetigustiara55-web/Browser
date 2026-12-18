package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VeloceDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VeloceObsidian,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = TextPrimaryDark,
    secondary = CobaltBoost,
    onSecondary = Color.White,
    secondaryContainer = VeloceCardDark,
    onSecondaryContainer = ElectricCyan,
    tertiary = EmeraldShield,
    onTertiary = VeloceObsidian,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = EmeraldShield,
    background = VeloceObsidian,
    onBackground = TextPrimaryDark,
    surface = VeloceSlate,
    onSurface = TextPrimaryDark,
    surfaceVariant = VeloceCardDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = VeloceBorderDark,
    error = CoralAlert,
    onError = Color.White
)

private val VeloceLightColorScheme = lightColorScheme(
    primary = DeepCobalt,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = TextPrimaryLight,
    secondary = TealBoost,
    onSecondary = Color.White,
    secondaryContainer = VeloceCardLight,
    onSecondaryContainer = DeepCobalt,
    tertiary = Color(0xFF00875A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3F8E2),
    onTertiaryContainer = Color(0xFF005236),
    background = VeloceSnow,
    onBackground = TextPrimaryLight,
    surface = VeloceCloud,
    onSurface = TextPrimaryLight,
    surfaceVariant = VeloceCardLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = VeloceBorderLight,
    error = Color(0xFFD32F2F),
    onError = Color.White
)

val VeloceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VeloceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VeloceDarkColorScheme else VeloceLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = VeloceShapes,
        content = content
    )
}
