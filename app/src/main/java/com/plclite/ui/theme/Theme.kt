package com.plclite.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PlcLiteColors = darkColorScheme(
    primary = Mint,
    onPrimary = Ink,
    primaryContainer = Mint.copy(alpha = 0.14f),
    onPrimaryContainer = Mint,
    secondary = Amber,
    onSecondary = Ink,
    secondaryContainer = Amber.copy(alpha = 0.14f),
    onSecondaryContainer = Amber,
    background = Ink,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = TextMuted,
    error = Danger,
    onError = Ink,
    errorContainer = Danger.copy(alpha = 0.12f),
    onErrorContainer = Danger,
    outline = Outline,
)

@Composable
fun PlcLiteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PlcLiteColors,
        typography = Typography,
        content = content,
    )
}
