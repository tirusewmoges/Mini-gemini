package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = AuroraPrimaryDark,
    onPrimary = AuroraOnPrimaryDark,
    primaryContainer = AuroraPrimaryContainerDark,
    onPrimaryContainer = AuroraOnPrimaryContainerDark,
    secondary = AuroraSecondaryDark,
    onSecondary = AuroraOnSecondaryDark,
    secondaryContainer = AuroraSecondaryContainerDark,
    onSecondaryContainer = AuroraOnSecondaryContainerDark,
    tertiary = AuroraTertiaryDark,
    onTertiary = AuroraOnTertiaryDark,
    tertiaryContainer = AuroraTertiaryContainerDark,
    onTertiaryContainer = AuroraOnTertiaryContainerDark,
    background = AuroraBackgroundDark,
    onBackground = AuroraOnSurfaceDark,
    surface = AuroraSurfaceDark,
    onSurface = AuroraOnSurfaceDark,
    surfaceVariant = AuroraSurfaceVariantDark,
    onSurfaceVariant = AuroraOnSurfaceVariantDark,
    surfaceContainerHigh = AuroraSurfaceContainerHighDark,
    outline = AuroraOutlineDark,
    error = AuroraErrorDark,
    onError = AuroraOnErrorDark,
    errorContainer = AuroraErrorContainerDark,
    onErrorContainer = AuroraOnErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = AuroraPrimaryLight,
    onPrimary = AuroraOnPrimaryLight,
    primaryContainer = AuroraPrimaryContainerLight,
    onPrimaryContainer = AuroraOnPrimaryContainerLight,
    secondary = AuroraSecondaryLight,
    onSecondary = AuroraOnSecondaryLight,
    secondaryContainer = AuroraSecondaryContainerLight,
    onSecondaryContainer = AuroraOnSecondaryContainerLight,
    tertiary = AuroraTertiaryLight,
    onTertiary = AuroraOnTertiaryLight,
    tertiaryContainer = AuroraTertiaryContainerLight,
    onTertiaryContainer = AuroraOnTertiaryContainerLight,
    background = AuroraBackgroundLight,
    onBackground = AuroraOnSurfaceLight,
    surface = AuroraSurfaceLight,
    onSurface = AuroraOnSurfaceLight,
    surfaceVariant = AuroraSurfaceVariantLight,
    onSurfaceVariant = AuroraOnSurfaceVariantLight,
    surfaceContainerHigh = AuroraSurfaceContainerHighLight,
    outline = AuroraOutlineLight,
    error = AuroraErrorLight,
    onError = AuroraOnErrorLight,
    errorContainer = AuroraErrorContainerLight,
    onErrorContainer = AuroraOnErrorContainerLight,
)

val MiniGeminiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MiniGeminiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MiniGeminiTypography,
        shapes = MiniGeminiShapes,
        content = content
    )
}
