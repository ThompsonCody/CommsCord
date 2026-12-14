package com.overdrive.app.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.overdrive.app.R

internal val CommsCordAmber = Color(0xFFFFC247)
internal val CommsCordCobalt = Color(0xFF63AEFF)
internal val CommsCordLine = Color(0xFF294766)
internal val CommsCordCutCorners = CutCornerShape(topStart = 9.dp, bottomEnd = 9.dp)

@OptIn(ExperimentalTextApi::class)
internal val CommsCordGeist = FontFamily(
    Font(R.font.geist, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.geist, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.geist, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.geist, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

internal val CommsCordMono = FontFamily(Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold))

private val DefaultTypography = Typography()
private val CommsCordTypography = DefaultTypography.copy(
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = CommsCordGeist),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = CommsCordGeist),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = CommsCordGeist, fontWeight = FontWeight.SemiBold),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = CommsCordGeist, fontWeight = FontWeight.SemiBold),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = CommsCordGeist, fontWeight = FontWeight.SemiBold),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = CommsCordGeist),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = CommsCordGeist),
)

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
    MaterialTheme(colorScheme = CommsCordColors, typography = CommsCordTypography, content = content)
}
