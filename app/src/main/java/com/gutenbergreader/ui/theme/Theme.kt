package com.gutenbergreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// A warm, paper-and-leather palette. Every container role is set explicitly so no
// baseline (lavender) surface leaks into bars, cards or sheets.
private val LightColors = lightColorScheme(
    primary = Color(0xFF7C4F25), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC0), onPrimaryContainer = Color(0xFF2E1500),
    secondary = Color(0xFF725A47), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFEDCC4), onSecondaryContainer = Color(0xFF29180A),
    tertiary = Color(0xFF5D6136), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE2E6AF), onTertiaryContainer = Color(0xFF1A1D00),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF221A15),
    surface = Color(0xFFFFF8F5), onSurface = Color(0xFF221A15),
    surfaceVariant = Color(0xFFF3DFD2), onSurfaceVariant = Color(0xFF52443B),
    outline = Color(0xFF84746A), outlineVariant = Color(0xFFD6C3B7),
    surfaceDim = Color(0xFFE7D7CF), surfaceBright = Color(0xFFFFF8F5),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF1EA),
    surfaceContainer = Color(0xFFFAEBE3), surfaceContainerHigh = Color(0xFFF4E5DD),
    surfaceContainerHighest = Color(0xFFEEE0D8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF1BB87), onPrimary = Color(0xFF4A2800),
    primaryContainer = Color(0xFF633B11), onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFFE1C1A8), onSecondary = Color(0xFF402C1C),
    secondaryContainer = Color(0xFF594231), onSecondaryContainer = Color(0xFFFEDCC4),
    tertiary = Color(0xFFC6CA95), onTertiary = Color(0xFF2F320C),
    tertiaryContainer = Color(0xFF454A21), onTertiaryContainer = Color(0xFFE2E6AF),
    background = Color(0xFF19120D), onBackground = Color(0xFFEFE0D7),
    surface = Color(0xFF19120D), onSurface = Color(0xFFEFE0D7),
    surfaceVariant = Color(0xFF52443B), onSurfaceVariant = Color(0xFFD6C3B7),
    outline = Color(0xFF9F8D82), outlineVariant = Color(0xFF52443B),
    surfaceDim = Color(0xFF19120D), surfaceBright = Color(0xFF413731),
    surfaceContainerLowest = Color(0xFF140D08), surfaceContainerLow = Color(0xFF221A15),
    surfaceContainer = Color(0xFF261E18), surfaceContainerHigh = Color(0xFF312822),
    surfaceContainerHighest = Color(0xFF3D332C),
)

private val BaseTypography = Typography()

/** Serif headings give the app a bookish voice; body text stays in the system face. */
private val AppTypography = BaseTypography.copy(
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = FontFamily.Serif),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = FontFamily.Serif),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = FontFamily.Serif),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = FontFamily.Serif),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = FontFamily.Serif),
)

@Composable
fun GutenbergReaderTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
