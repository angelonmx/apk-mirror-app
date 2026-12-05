package com.angelonmx.apkmirror.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF4A2FC4), onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF), onPrimaryContainer = Color(0xFF1B0A66),
    secondary = Color(0xFF00695F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFB9F2E8), onSecondaryContainer = Color(0xFF00201C),
    tertiary = Color(0xFFB23A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCB), onTertiaryContainer = Color(0xFF3A0B00),
    background = Color(0xFFFFFBFF), onBackground = Color(0xFF1C1B1F),
    surface = Color(0xFFFFFBFF), onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Color(0xFFEDE7F6), onSurfaceVariant = Color(0xFF332D41),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFCABEFF), onPrimary = Color(0xFF2A0F9A),
    primaryContainer = Color(0xFF4A2FC4), onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFF4FD8C8), onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF00504A), onSecondaryContainer = Color(0xFFB9F2E8),
    tertiary = Color(0xFFFFB693), onTertiary = Color(0xFF5A1A00),
    tertiaryContainer = Color(0xFF822800), onTertiaryContainer = Color(0xFFFFDBCB),
    background = Color(0xFF14121A), onBackground = Color(0xFFE6E1E9),
    surface = Color(0xFF14121A), onSurface = Color(0xFFE6E1E9),
    surfaceVariant = Color(0xFF2B2538), onSurfaceVariant = Color(0xFFE0D8EE),
    error = Color(0xFFF2B8B5),
)

/** accent -> (light primary, light container, dark primary, dark container) */
private val accents = mapOf(
    "violet" to listOf(0xFF4A2FC4, 0xFFE6DEFF, 0xFFCABEFF, 0xFF4A2FC4),
    "blue" to listOf(0xFF0B57D0, 0xFFD3E3FD, 0xFFA8C7FA, 0xFF0842A0),
    "green" to listOf(0xFF1B6B2F, 0xFFB8F0C0, 0xFF9CD6A5, 0xFF0F5223),
    "orange" to listOf(0xFFA84300, 0xFFFFDBCB, 0xFFFFB693, 0xFF7A3000),
    "red" to listOf(0xFFB3261E, 0xFFFFDAD6, 0xFFFFB4AB, 0xFF8C1D18),
    "pink" to listOf(0xFFA0306B, 0xFFFFD8E8, 0xFFFFB0D2, 0xFF7C2352),
)

/** Light, dark or system; an accent color; optional high contrast (pure black and white). Text/background pairs keep strong contrast. */
@Composable
fun AppTheme(look: MainViewModel.Look, content: @Composable () -> Unit) {
    val dark = when (look.mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val c = accents.getValue(look.accent).map { Color(it) }
    var scheme = if (dark) Dark.copy(primary = c[2], onPrimary = Color(0xFF101010), primaryContainer = c[3], onPrimaryContainer = Color.White)
                 else Light.copy(primary = c[0], onPrimary = Color.White, primaryContainer = c[1], onPrimaryContainer = Color(0xFF101010))
    if (look.contrast) scheme = if (dark) scheme.copy(
        background = Color.Black, surface = Color.Black, onBackground = Color.White, onSurface = Color.White,
        surfaceVariant = Color(0xFF1C1C1C), onSurfaceVariant = Color.White, primary = Color(0xFFFFFF66), onPrimary = Color.Black)
    else scheme.copy(
        background = Color.White, surface = Color.White, onBackground = Color.Black, onSurface = Color.Black,
        surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color.Black, primary = c[3].takeIf { false } ?: c[0], onPrimary = Color.White)
    MaterialTheme(colorScheme = scheme, content = content)
}
