package com.weber.copilot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GhCanvas = Color(0xFF0D1117)
val GhSurface = Color(0xFF161B22)
val GhSurfaceElevated = Color(0xFF1F242D)
val GhBorder = Color(0xFF30363D)
val GhTextPrimary = Color(0xFFE6EDF3)
val GhTextMuted = Color(0xFF8B949E)
val GhBlue = Color(0xFF58A6FF)
val GhPurple = Color(0xFFA371F7)
val GhGreen = Color(0xFF3FB950)
val GhRed = Color(0xFFF85149)
val GhAmber = Color(0xFFD29922)

private val GitHubDarkColors = darkColorScheme(
    primary = GhBlue,
    onPrimary = Color(0xFF0D1117),
    secondary = GhPurple,
    onSecondary = Color.White,
    tertiary = GhGreen,
    background = GhCanvas,
    onBackground = GhTextPrimary,
    surface = GhSurface,
    onSurface = GhTextPrimary,
    surfaceVariant = GhSurfaceElevated,
    onSurfaceVariant = GhTextMuted,
    outline = GhBorder,
    error = GhRed,
    onError = Color.White
)

@Composable
fun GitHubCopilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GitHubDarkColors,
        content = content
    )
}
