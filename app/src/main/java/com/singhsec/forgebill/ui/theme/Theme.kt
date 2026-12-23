package com.singhsec.forgebill.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF1C1917)
val Amber = Color(0xFFB45309)
val AmberBright = Color(0xFFF59E0B)
val Paper = Color(0xFFFAF7F2)
val Forest = Color(0xFF14532D)

private val LightColors = lightColorScheme(
    primary = Amber, onPrimary = Color.White,
    secondary = Forest, onSecondary = Color.White,
    background = Paper, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFF0E9DE), onSurfaceVariant = Color(0xFF57534E),
    outline = Color(0xFFD6CDBD),
)
private val DarkColors = darkColorScheme(
    primary = AmberBright, onPrimary = Ink,
    secondary = Color(0xFF86EFAC), onSecondary = Color(0xFF052E16),
    background = Color(0xFF141210), onBackground = Color(0xFFF5F0E8),
    surface = Color(0xFF201C19), onSurface = Color(0xFFF5F0E8),
    surfaceVariant = Color(0xFF2C2622), onSurfaceVariant = Color(0xFFC9BFB2),
    outline = Color(0xFF44403C),
)

@Composable
fun HammerBillTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
