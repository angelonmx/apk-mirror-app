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

/** Follows the system light/dark setting. Text/background pairs are Material roles chosen for strong contrast. */
@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
