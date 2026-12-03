package com.overdrive.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CommsCordLime = Color(0xFFC7F84A)

private val CommsCordColors = darkColorScheme(
    primary = CommsCordLime,
    onPrimary = Color(0xFF172000),
    background = Color(0xFF111317),
    onBackground = Color(0xFFF3F3EC),
    surface = Color(0xFF1B1E24),
    onSurface = Color(0xFFF3F3EC),
    onSurfaceVariant = Color(0xFFB5BAC5),
    surfaceVariant = Color(0xFF292D35),
    outlineVariant = Color(0xFF3A3F48),
)

@Composable
fun CommsCordTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CommsCordColors, content = content)
}
