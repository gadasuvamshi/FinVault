package com.finvault.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8EADD),
    onPrimaryContainer = Color(0xFF00210A),
    secondary = Color(0xFF4F86C6),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF101513),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101513),
    surfaceVariant = Color(0xFFE6ECEA),
    onSurfaceVariant = Color(0xFF45504C),
    error = RedDown
)

private val DarkColors = darkColorScheme(
    primary = TealLight,
    onPrimary = Color(0xFF00201A),
    primaryContainer = TealDark,
    onPrimaryContainer = Color(0xFFB8EADD),
    secondary = Color(0xFF9EC3F0),
    background = Color(0xFF0F1512),
    onBackground = Color(0xFFE2E6E4),
    surface = Color(0xFF161D1A),
    onSurface = Color(0xFFE2E6E4),
    surfaceVariant = Color(0xFF2A322F),
    onSurfaceVariant = Color(0xFFBEC9C4),
    error = Coral
)

@Composable
fun FinVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
