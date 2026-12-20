package com.focuslock.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OkGreen = Color(0xFF2E9E5B)

private val Light = lightColorScheme(
    primary = Color(0xFF3D4BD6), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E3FF), onPrimaryContainer = Color(0xFF0A1070),
    background = Color(0xFFFAFAFC), onBackground = Color(0xFF16171B),
    surface = Color(0xFFFAFAFC), onSurface = Color(0xFF16171B),
    surfaceVariant = Color(0xFFE6E7EE), onSurfaceVariant = Color(0xFF45464F),
    surfaceContainer = Color(0xFFF0F1F6), error = Color(0xFFBA1A1A),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFAEB4FF), onPrimary = Color(0xFF14197A),
    primaryContainer = Color(0xFF2A3399), onPrimaryContainer = Color(0xFFE1E3FF),
    background = Color(0xFF0F1013), onBackground = Color(0xFFE6E6EB),
    surface = Color(0xFF0F1013), onSurface = Color(0xFFE6E6EB),
    surfaceVariant = Color(0xFF2B2D35), onSurfaceVariant = Color(0xFFC6C6D0),
    surfaceContainer = Color(0xFF1A1C21), error = Color(0xFFFFB4AB),
)

@Composable
fun FocusLockTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
