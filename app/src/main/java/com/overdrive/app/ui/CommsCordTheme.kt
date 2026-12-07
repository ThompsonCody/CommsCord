package com.overdrive.app.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val CommsCordAmber = Color(0xFFFFC247)
internal val CommsCordCobalt = Color(0xFF63AEFF)
internal val CommsCordLine = Color(0xFF294766)
internal val CommsCordCutCorners = CutCornerShape(topStart = 9.dp, bottomEnd = 9.dp)

private val CommsCordColors = darkColorScheme(
    primary = CommsCordCobalt,
    onPrimary = Color(0xFF04172E),
    secondary = CommsCordAmber,
    onSecondary = Color(0xFF2B1900),
    background = Color(0xFF071020),
    onBackground = Color(0xFFF0F5FF),
    surface = Color(0xFF0D1B30),
    onSurface = Color(0xFFF0F5FF),
    onSurfaceVariant = Color(0xFFB6C5DB),
    surfaceVariant = Color(0xFF14243D),
    outline = Color(0xFF62728B),
    outlineVariant = CommsCordLine,
    error = Color(0xFFFFB1A8),
)

@Composable
fun CommsCordTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CommsCordColors, content = content)
}
