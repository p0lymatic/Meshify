package com.polymatic.meshify.ui

import androidx.compose.foundation.isSystemInDarkTheme
import android.os.Build
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

private val LightColors = lightColorScheme(
    primary = Color(0xFF005DAA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E3FF),
    onPrimaryContainer = Color(0xFF001C3A),
    inversePrimary = Color(0xFFA6C8FF),
    secondary = Color(0xFF426556),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC5EBD7),
    onSecondaryContainer = Color(0xFF002116),
    tertiary = Color(0xFF745287),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF4DAFF),
    onTertiaryContainer = Color(0xFF2D113F),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDFE3EB),
    onSurfaceVariant = Color(0xFF43474E),
    outline = Color(0xFF737780),
    outlineVariant = Color(0xFFC3C7CF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F3F9),
    surfaceContainer = Color(0xFFEBEEF5),
    surfaceContainerHigh = Color(0xFFE6E8EF),
    surfaceContainerHighest = Color(0xFFE0E2E9),
    surfaceBright = Color(0xFFF8F9FF),
    surfaceDim = Color(0xFFD8DAE1),
    inverseSurface = Color(0xFF2E3036),
    inverseOnSurface = Color(0xFFF0F0F7),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA6C8FF),
    onPrimary = Color(0xFF00315D),
    primaryContainer = Color(0xFF004781),
    onPrimaryContainer = Color(0xFFD4E3FF),
    inversePrimary = Color(0xFF005DAA),
    secondary = Color(0xFFAAD0BD),
    onSecondary = Color(0xFF15372B),
    secondaryContainer = Color(0xFF2C4E40),
    onSecondaryContainer = Color(0xFFC5EBD7),
    tertiary = Color(0xFFE2B9F5),
    onTertiary = Color(0xFF442656),
    tertiaryContainer = Color(0xFF5C3B6E),
    onTertiaryContainer = Color(0xFFF4DAFF),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE0E2E9),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C7CF),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2025),
    surfaceContainerHigh = Color(0xFF272A2F),
    surfaceContainerHighest = Color(0xFF32353A),
    surfaceBright = Color(0xFF37393F),
    surfaceDim = Color(0xFF111318),
    inverseSurface = Color(0xFFE0E2E9),
    inverseOnSurface = Color(0xFF2E3036),
)

@Composable
internal fun MeshifyTheme(useMonet: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = when {
        useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialExpressiveTheme(colorScheme = colors, content = content)
}

internal val emphasizedHeadline
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium)
