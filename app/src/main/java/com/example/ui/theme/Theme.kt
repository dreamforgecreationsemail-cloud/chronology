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

private val LightColorScheme = lightColorScheme(
    primary = SlateNavy,
    onPrimary = Color.White,
    primaryContainer = SlateNavyContainer,
    onPrimaryContainer = SlateNavyOnContainer,
    secondary = TealArchive,
    onSecondary = Color.White,
    secondaryContainer = TealArchiveContainer,
    onSecondaryContainer = TealArchiveOnContainer,
    tertiary = BurnishedAmber,
    onTertiary = Color.White,
    tertiaryContainer = BurnishedAmberContainer,
    onTertiaryContainer = BurnishedAmberOnContainer,
    background = ParchmentBackground,
    onBackground = InkPrimary,
    surface = ParchmentSurface,
    onSurface = InkPrimary,
    surfaceVariant = ParchmentSurfaceLow,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ParchmentSurface,
    surfaceContainerLow = ParchmentSurfaceLow,
    surfaceContainer = ParchmentSurfaceLow,
    surfaceContainerHigh = ParchmentSurfaceHigh,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFADC6FF),
    onPrimary = SlateNavyDeep,
    primaryContainer = Color(0xFF223654),
    onPrimaryContainer = Color(0xFFE3ECFF),
    secondary = TealArchiveBright,
    onSecondary = Color(0xFF002728),
    secondaryContainer = Color(0xFF144244),
    onSecondaryContainer = Color(0xFFBFEFEF),
    tertiary = BurnishedAmberBright,
    onTertiary = Color(0xFF331800),
    tertiaryContainer = Color(0xFF522D06),
    onTertiaryContainer = Color(0xFFFFE1BD),
    background = DarkSlateBg,
    onBackground = DarkInkPrimary,
    surface = DarkSlateSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSlateSurfaceLow,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLowest = DarkSlateBg,
    surfaceContainerLow = DarkSlateSurface,
    surfaceContainer = DarkSlateSurfaceLow,
    surfaceContainerHigh = DarkSlateSurfaceHigh,
    outline = DarkSlateOutline,
    outlineVariant = Color(0xFF2B384D),
    error = ErrorRedDark,
    onError = Color(0xFF601410),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFF9DEDC)
)

private val HighContrastLightColorScheme = lightColorScheme(
    primary = HcLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E8F0),
    onPrimaryContainer = HcLightInk,
    secondary = HcLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6EFEF),
    onSecondaryContainer = HcLightInk,
    tertiary = Color(0xFF7C3A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4C4),
    onTertiaryContainer = HcLightInk,
    background = HcLightBg,
    onBackground = HcLightInk,
    surface = HcLightSurface,
    onSurface = HcLightInk,
    surfaceVariant = HcLightSurfaceVariant,
    onSurfaceVariant = HcLightInk,
    surfaceContainerLowest = HcLightSurface,
    surfaceContainerLow = HcLightSurfaceVariant,
    surfaceContainer = HcLightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE5E7EB),
    outline = HcLightInk,
    outlineVariant = Color(0xFF4B5563),
    error = Color(0xFF991B1B),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = HcLightInk
)

private val HighContrastDarkColorScheme = darkColorScheme(
    primary = HcDarkPrimary,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2A2200),
    onPrimaryContainer = HcDarkInk,
    secondary = HcDarkSecondary,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF003838),
    onSecondaryContainer = HcDarkInk,
    tertiary = Color(0xFFFFB74D),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF3E2200),
    onTertiaryContainer = HcDarkInk,
    background = HcDarkBg,
    onBackground = HcDarkInk,
    surface = HcDarkSurface,
    onSurface = HcDarkInk,
    surfaceVariant = HcDarkSurfaceVariant,
    onSurfaceVariant = HcDarkInk,
    surfaceContainerLowest = HcDarkBg,
    surfaceContainerLow = HcDarkSurface,
    surfaceContainer = HcDarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF1F2937),
    outline = HcDarkInk,
    outlineVariant = Color(0xFF9CA3AF),
    error = Color(0xFFFF8A80),
    onError = Color.Black,
    errorContainer = Color(0xFF5F0B0B),
    onErrorContainer = HcDarkInk
)

val ChronologyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun ChronologyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkColorScheme
        highContrast && !darkTheme -> HighContrastLightColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChronologyTypography,
        shapes = ChronologyShapes,
        content = content
    )
}
