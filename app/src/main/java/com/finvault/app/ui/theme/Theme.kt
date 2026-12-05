package com.finvault.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// A clean, modern light theme: white surfaces, soft blue-tinted background,
// vivid blue primary with light-blue containers. Always light, by design.
private val LightColors = lightColorScheme(
    primary = BluePrimary,
    onPrimary = Color.White,
    primaryContainer = BlueLight,
    onPrimaryContainer = Color(0xFF0A2472),
    secondary = Cyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDF2FA),
    onSecondaryContainer = Color(0xFF042A33),
    background = Color(0xFFF4F8FF),
    onBackground = Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9EFFB),
    onSurfaceVariant = Color(0xFF49556E),
    outline = Color(0xFFB9C6E0),
    outlineVariant = Color(0xFFD7E1F5),
    error = RedDown,
    onError = Color.White
)

@Composable
fun FinVaultTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = Typography(),
        content = content
    )
}
