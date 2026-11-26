package com.example.babenitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = SurfaceDark,
    secondary = AccentIndigo,
    onSecondary = TextPrimaryDark,
    tertiary = SafeGreen,
    background = SurfaceDark,
    onBackground = TextPrimaryDark,
    surface = CardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    error = RiskRed,
    onError = TextPrimaryDark
)

private val LightColorScheme = lightColorScheme(
    primary = AccentIndigo,
    onPrimary = CardLight,
    secondary = AccentBlue,
    onSecondary = TextPrimaryLight,
    tertiary = SafeGreen,
    background = SurfaceLight,
    onBackground = TextPrimaryLight,
    surface = CardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    error = RiskRed,
    onError = CardLight
)

@Composable
fun BabenitorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
