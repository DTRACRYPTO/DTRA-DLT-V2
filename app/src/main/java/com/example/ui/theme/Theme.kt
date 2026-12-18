package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DtraDarkColorScheme = darkColorScheme(
    primary = QuantumTeal,
    onPrimary = QuantumTealDark,
    primaryContainer = QuantumTealContainer,
    onPrimaryContainer = QuantumTealSoft,
    secondary = LatticeCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = LatticeCyanContainer,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = EmeraldVerified,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldVerified,
    error = CrimsonTamper,
    onError = ObsidianBg,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonTamper,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline
)

private val DtraLightColorScheme = lightColorScheme(
    primary = QuantumTealLightPrimary,
    onPrimary = LightSurface,
    primaryContainer = QuantumTealLightContainer,
    onPrimaryContainer = QuantumTealDark,
    secondary = LatticeCyanContainer,
    onSecondary = LightSurface,
    secondaryContainer = LightSurfaceHigh,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = EmeraldContainer,
    onTertiary = LightSurface,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldVerified,
    error = CrimsonContainer,
    onError = LightSurface,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonTamper,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    outlineVariant = LightOutline
)

val DtraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DtraQuantumTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme || isSystemInDarkTheme()) DtraDarkColorScheme else DtraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = DtraTypography,
        shapes = DtraShapes,
        content = content
    )
}
