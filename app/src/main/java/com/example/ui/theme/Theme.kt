package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.data.AccentStyle
import com.example.data.UiScale

val LocalUiScale = staticCompositionLocalOf { UiScale.NORMAL }

private val EmberDarkColorScheme = darkColorScheme(
    primary = EmberPrimaryDark,
    onPrimary = EmberOnPrimaryDark,
    primaryContainer = EmberPrimaryContainerDark,
    onPrimaryContainer = EmberOnPrimaryContainerDark,
    secondary = EmberSecondaryDark,
    onSecondary = EmberOnSecondaryDark,
    secondaryContainer = EmberSecondaryContainerDark,
    onSecondaryContainer = EmberOnSecondaryContainerDark,
    tertiary = EmberTertiaryDark,
    onTertiary = EmberOnTertiaryDark,
    tertiaryContainer = EmberTertiaryContainerDark,
    onTertiaryContainer = EmberOnTertiaryContainerDark,
    background = EmberBackgroundDark,
    onBackground = EmberOnSurfaceDark,
    surface = EmberSurfaceDark,
    onSurface = EmberOnSurfaceDark,
    surfaceVariant = EmberSurfaceVariantDark,
    onSurfaceVariant = EmberOnSurfaceVariantDark,
    surfaceContainerHigh = EmberSurfaceContainerHighDark,
    outline = EmberOutlineDark,
    error = AuroraErrorDark,
    onError = AuroraOnErrorDark,
    errorContainer = AuroraErrorContainerDark,
    onErrorContainer = AuroraOnErrorContainerDark,
)

private val EmberLightColorScheme = lightColorScheme(
    primary = EmberPrimaryLight,
    onPrimary = EmberOnPrimaryLight,
    primaryContainer = EmberPrimaryContainerLight,
    onPrimaryContainer = EmberOnPrimaryContainerLight,
    secondary = EmberSecondaryLight,
    onSecondary = EmberOnSecondaryLight,
    secondaryContainer = EmberSecondaryContainerLight,
    onSecondaryContainer = EmberOnSecondaryContainerLight,
    tertiary = EmberTertiaryLight,
    onTertiary = EmberOnTertiaryLight,
    tertiaryContainer = EmberTertiaryContainerLight,
    onTertiaryContainer = EmberOnTertiaryContainerLight,
    background = EmberBackgroundLight,
    onBackground = EmberOnSurfaceLight,
    surface = EmberSurfaceLight,
    onSurface = EmberOnSurfaceLight,
    surfaceVariant = EmberSurfaceVariantLight,
    onSurfaceVariant = EmberOnSurfaceVariantLight,
    surfaceContainerHigh = EmberSurfaceContainerHighLight,
    outline = EmberOutlineLight,
    error = AuroraErrorLight,
    onError = AuroraOnErrorLight,
    errorContainer = AuroraErrorContainerLight,
    onErrorContainer = AuroraOnErrorContainerLight,
)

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

fun colorSchemeFor(darkTheme: Boolean, accentStyle: AccentStyle): ColorScheme {
    val base = if (darkTheme) DarkColorScheme else LightColorScheme
    return when (accentStyle) {
        AccentStyle.EMBER -> if (darkTheme) EmberDarkColorScheme else EmberLightColorScheme
        AccentStyle.AURORA -> base
        AccentStyle.EMERALD -> if (darkTheme) {
            base.copy(
                primary = EmeraldPrimaryDark,
                onPrimary = EmeraldOnPrimaryDark,
                primaryContainer = EmeraldPrimaryContainerDark,
                onPrimaryContainer = EmeraldOnPrimaryContainerDark,
                secondary = EmeraldSecondaryDark,
                onSecondary = EmeraldOnSecondaryDark,
                secondaryContainer = EmeraldSecondaryContainerDark,
                onSecondaryContainer = EmeraldOnSecondaryContainerDark
            )
        } else {
            base.copy(
                primary = EmeraldPrimaryLight,
                onPrimary = EmeraldOnPrimaryLight,
                primaryContainer = EmeraldPrimaryContainerLight,
                onPrimaryContainer = EmeraldOnPrimaryContainerLight,
                secondary = EmeraldSecondaryLight,
                onSecondary = EmeraldOnSecondaryLight,
                secondaryContainer = EmeraldSecondaryContainerLight,
                onSecondaryContainer = EmeraldOnSecondaryContainerLight
            )
        }

        AccentStyle.CRIMSON -> if (darkTheme) {
            base.copy(
                primary = CrimsonPrimaryDark,
                onPrimary = CrimsonOnPrimaryDark,
                primaryContainer = CrimsonPrimaryContainerDark,
                onPrimaryContainer = CrimsonOnPrimaryContainerDark,
                secondary = CrimsonSecondaryDark,
                onSecondary = CrimsonOnSecondaryDark,
                secondaryContainer = CrimsonSecondaryContainerDark,
                onSecondaryContainer = CrimsonOnSecondaryContainerDark
            )
        } else {
            base.copy(
                primary = CrimsonPrimaryLight,
                onPrimary = CrimsonOnPrimaryLight,
                primaryContainer = CrimsonPrimaryContainerLight,
                onPrimaryContainer = CrimsonOnPrimaryContainerLight,
                secondary = CrimsonSecondaryLight,
                onSecondary = CrimsonOnSecondaryLight,
                secondaryContainer = CrimsonSecondaryContainerLight,
                onSecondaryContainer = CrimsonOnSecondaryContainerLight
            )
        }

        AccentStyle.SOLAR -> if (darkTheme) {
            base.copy(
                primary = SolarPrimaryDark,
                onPrimary = SolarOnPrimaryDark,
                primaryContainer = SolarPrimaryContainerDark,
                onPrimaryContainer = SolarOnPrimaryContainerDark,
                secondary = SolarSecondaryDark,
                onSecondary = SolarOnSecondaryDark,
                secondaryContainer = SolarSecondaryContainerDark,
                onSecondaryContainer = SolarOnSecondaryContainerDark
            )
        } else {
            base.copy(
                primary = SolarPrimaryLight,
                onPrimary = SolarOnPrimaryLight,
                primaryContainer = SolarPrimaryContainerLight,
                onPrimaryContainer = SolarOnPrimaryContainerLight,
                secondary = SolarSecondaryLight,
                onSecondary = SolarOnSecondaryLight,
                secondaryContainer = SolarSecondaryContainerLight,
                onSecondaryContainer = SolarOnSecondaryContainerLight
            )
        }
    }
}

val MiniGeminiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MiniGeminiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    uiScale: UiScale = UiScale.NORMAL,
    accentStyle: AccentStyle = AccentStyle.EMBER,
    content: @Composable () -> Unit
) {
    val colorScheme = remember(darkTheme, accentStyle) {
        colorSchemeFor(darkTheme = darkTheme, accentStyle = accentStyle)
    }
    val typography = remember(uiScale.textFactor) {
        scaledTypography(uiScale.textFactor)
    }

    CompositionLocalProvider(LocalUiScale provides uiScale) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = MiniGeminiShapes,
            content = content
        )
    }
}
