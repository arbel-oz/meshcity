package com.citymesh.poc.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection

private val DARK =
    darkColorScheme(
        primary = Color(0xFF39E75F),
        onPrimary = Color(0xFF00210A),
        secondary = Color(0xFFFFA63D),
        onSecondary = Color(0xFF2B1700),
        background = Color(0xFF050806),
        onBackground = Color(0xFFD5F5DC),
        surface = Color(0xFF050806),
        onSurface = Color(0xFFD5F5DC),
        surfaceVariant = Color(0xFF121A14),
        onSurfaceVariant = Color(0xFF86A38D),
        primaryContainer = Color(0xFF123D1E),
        onPrimaryContainer = Color(0xFFB5F7C3),
        secondaryContainer = Color(0xFF123D1E),
        onSecondaryContainer = Color(0xFFB5F7C3),
        surfaceContainerLow = Color(0xFF0D130F),
        surfaceContainer = Color(0xFF111812),
        surfaceContainerHigh = Color(0xFF151E17),
        surfaceContainerHighest = Color(0xFF1C271F),
        outline = Color(0xFF55705C),
        outlineVariant = Color(0xFF1F2D23),
        error = Color(0xFFFF7B72),
    )

private val LIGHT =
    lightColorScheme(
        primary = Color(0xFF00702A),
        onPrimary = Color.White,
        secondary = Color(0xFFA34F00),
        onSecondary = Color.White,
        background = Color(0xFFFBFDFA),
        onBackground = Color(0xFF14211A),
        surface = Color(0xFFFBFDFA),
        onSurface = Color(0xFF14211A),
        surfaceVariant = Color(0xFFEAF2EB),
        onSurfaceVariant = Color(0xFF4C6353),
        primaryContainer = Color(0xFFC3EFCC),
        onPrimaryContainer = Color(0xFF00210A),
        secondaryContainer = Color(0xFFC3EFCC),
        onSecondaryContainer = Color(0xFF00210A),
        surfaceContainerLow = Color(0xFFF3F8F3),
        surfaceContainer = Color(0xFFEEF5EF),
        surfaceContainerHigh = Color(0xFFE8F0E9),
        surfaceContainerHighest = Color(0xFFE1EBE3),
        outline = Color(0xFF6B8372),
        outlineVariant = Color(0xFFD3E0D6),
        error = Color(0xFFB3261E),
    )

private fun TextStyle.mono() = copy(fontFamily = FontFamily.Monospace)

private val TYPOGRAPHY =
    Typography().run {
        copy(
            headlineSmall = headlineSmall.mono(),
            titleLarge = titleLarge.mono(),
            titleMedium = titleMedium.mono(),
            bodyLarge = bodyLarge.mono(),
            bodyMedium = bodyMedium.mono(),
            bodySmall = bodySmall.mono(),
            labelLarge = labelLarge.mono(),
            labelMedium = labelMedium.mono(),
            labelSmall = labelSmall.mono(),
        )
    }

/**
 * The app's look: a green monospace terminal, dark or light with the system. The app's own text is
 * English only, so the layout stays left to right on a Hebrew phone too.
 */
@Composable
fun MeshTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        MaterialTheme(colorScheme = if (isDark) DARK else LIGHT, typography = TYPOGRAPHY, content = content)
    }
}
